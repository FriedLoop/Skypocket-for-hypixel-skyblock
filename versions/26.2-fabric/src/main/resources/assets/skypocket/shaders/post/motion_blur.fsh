#version 330
//#if MC>=260300
#extension GL_ARB_separate_shader_objects : require
//#endif
// Camera motion blur: per-pixel reprojection against the previous frame.
//
// This is the same family as the motion blur in shader packs (BSL / Complementary / Photon keep the
// previous frame's view-projection and reproject against it, and expose an intensity plus a
// max-velocity clamp) and as the client-side effect in Lunar / Badlion (which build a screen-space
// velocity from the camera's rotation and movement deltas, usually with a depth term so translation
// parallaxes while rotation smears everything). None of them have per-object motion vectors either -
// a running player does not blur in those either - so the whole-screen smear this produces when you
// walk or turn is the real thing, not an approximation of it.
//
// The velocity is built in two parts, and that split is what keeps this from failing to nothing:
//
//  * **Rotation**, which needs no depth at all. A point far enough away cannot be moved measurably by
//    the camera's translation, so reprojecting one gives exactly the rotation part of the velocity -
//    and a rotation smears near and far pixels alike, which is the effect people actually notice.
//  * **Parallax**, from the depth buffer on top: the difference between reprojecting the pixel's real
//    world position and the far-field one. Walking makes near geometry slide more than distant
//    geometry, and that is this term.
//
// So a depth buffer that turns out to be unusable, or a pixel whose depth did not come from the world
// projection (the first-person hand is drawn with a separate HUD projection), degrades the blur to
// rotation-only instead of to nothing - and the Java side's bounds catch the difference.
//
// **Coordinate convention (worth not guessing).** minecraft's `core/screenquad` vertex shader maps
// `texCoord` linearly onto clip space on *both* axes (`uv = 0` is NDC -1, `uv = 1` is NDC +1), so
// texCoord and clip space agree and neither axis is flipped - unlike a D3D-style texture coordinate.
// Getting that wrong mirrors the whole reconstruction, which turns every velocity into garbage.
//
// The chain runs main -> swap (this pass) -> main (vanilla's post/blit), and **the colour input must
// be bilinear** (see post_effect/motion_blur.json): with nearest sampling the taps snap to whole
// texels, so a few pixels of genuine motion average the same one or two texels and the effect is
// invisible while a large (wrong) velocity still smears visibly.

uniform sampler2D InSampler;
uniform sampler2D DepthSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

// Provided by the post-effect JSON (see post_effect/motion_blur.json) and patched live by
// MotionBlurRenderer. The matrices come first so every member sits on its natural std140 boundary
// without padding.
layout(std140) uniform BlurConfig {
    mat4 InvViewProj;
    mat4 PrevViewProj;
    float Strength;
    float Scale;
    float MaxRadius;
    float ZZeroToOne;
    float FarDepth;
    float MaxVelocity;
    float MaxParallax;
    float Debug;
    float CamX;
    float CamY;
    float CamZ;
};

//#if MC>=260300
layout(location = 0) in vec2 texCoord;
//#else
in vec2 texCoord;
//#endif
//#if MC>=260300
layout(location = 0) out vec4 fragColor;
//#else
out vec4 fragColor;
//#endif

const float DEPTH_EPSILON = 0.000001;
// Nothing to smear this close, and that band is where the first-person hand lives: it is drawn with
// the separate HUD projection, so its depth reprojects to a wrong place entirely.
const float MIN_DISTANCE = 1.5;
// How far away "the sky" counts as being: it has no depth to reconstruct (cleared), but it is a
// surface like any other and has to blur into itself when the camera turns.
const float SKY_DISTANCE = 1.0e6;
// Upper bound on the tap count. The actual number is chosen per pixel from the blur length (see main),
// never exceeds this, and is what keeps a long smear from showing its steps.
const int MAX_TAPS = 24;
// One tap per this many pixels of travel. A smear of 32 px therefore uses 22 taps, while a 2 px one
// uses the 4-tap floor: the sample density stays roughly constant instead of thinning out as the blur
// grows, which is what a fixed tap count did.
const float PIXELS_PER_TAP = 1.5;
// The floor exists because below it the weights are so close to 1 that the extra taps buy nothing.
const int MIN_TAPS = 4;

float rawDepth(vec2 uv) {
    // Explicit LOD 0: the callers are inside a divergent loop, where an implicit derivative would ask
    // for a mip the depth texture does not have - and where any filtering would blur the very edge the
    // same-surface test is trying to detect.
    return textureLod(DepthSampler, uv, 0.0).r;
}

bool emptyDepth(float depth) {
    return depth <= DEPTH_EPSILON || depth >= 1.0 - DEPTH_EPSILON;
}

/**
 * Per-pixel value in [0,1). Used to offset the sampling positions.
 *
 * <p>Hash without sine (Hoskins). The usual {@code fract(sin(dot(p, ...)) * 43758.5453)} loses
 * precision once the coordinate grows - and these are pixel coordinates, so four digits - which shows
 * up as the same few offsets repeating across the screen. This one stays well distributed at that
 * magnitude and costs three multiplies and a dot.
 */
float hash(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

/** Screen position (the space texCoord is in) to clip space - no flips, see the note above. */
vec2 toClip(vec2 uv) {
    return uv * 2.0 - 1.0;
}

/** World position of a pixel, from a depth value. */
vec3 worldPos(vec2 uv, float depth) {
    // The depth range is the device's - MC builds its matrix for [0,1] or for [-1,1] - and
    // ZZeroToOne says which, so the clip-space z fed to the inverse matrix always matches it.
    float clipZ = mix(depth * 2.0 - 1.0, depth, ZZeroToOne);
    vec4 world = InvViewProj * vec4(toClip(uv), clipZ, 1.0);
    return world.xyz / world.w;
}

/** Where a world point was on screen last frame, in screen space. False when it was behind the camera. */
bool previousScreenPos(vec3 world, out vec2 prevUV) {
    vec4 clip = PrevViewProj * vec4(world, 1.0);
    if (clip.w <= 0.0001) {
        return false;
    }
    prevUV = clip.xy / clip.w * 0.5 + 0.5;
    return true;
}

void main() {
    vec4 src = texture(InSampler, texCoord);
    bool debug = Debug > 0.5;

    // The rotation part: reproject the far-field point along this pixel's own ray.
    vec2 rotationVelocity = vec2(0.0);
    vec2 farUV;
    bool haveRotation = previousScreenPos(worldPos(texCoord, FarDepth), farUV);
    if (haveRotation) {
        rotationVelocity = farUV - texCoord;
    }

    // ... plus the parallax of this pixel's measured world position, when that depth is usable.
    vec2 velocity = rotationVelocity;
    float depth = rawDepth(texCoord);
    if (!emptyDepth(depth)) {
        vec3 here = worldPos(texCoord, depth);
        if (distance(here, vec3(CamX, CamY, CamZ)) >= MIN_DISTANCE) {
            vec2 objectUV;
            if (previousScreenPos(here, objectUV)) {
                vec2 parallax = objectUV - texCoord - rotationVelocity;
                // A usable parallax stays below what this frame's camera movement could produce at the
                // shallowest blurrable depth. Anything larger did not come from the world projection -
                // the hand, or a stale buffer after a teleport - and the rotation part stands.
                if (length(parallax) <= MaxParallax) {
                    velocity = objectUV - texCoord;
                }
            }
        }
    }

    if (debug) {
        // Deliberately exempt from every guard below: the point of this view is to answer "is a
        // velocity being computed here at all?", which a guard could otherwise hide.
        vec2 shown = abs(velocity * max(Strength * Scale, 1.0) * InSize.y) / max(MaxRadius, 1.0);
        fragColor = vec4(shown.x, shown.y, max(shown.x, shown.y), 1.0);
        return;
    }

    if (Strength * Scale <= 0.0 || !haveRotation) {
        fragColor = src;
        return;
    }
    // More screen motion than the camera could possibly have produced this frame: trust the rotation
    // part (which is depth-free) rather than smearing whatever came out.
    if (length(velocity) > MaxVelocity) {
        velocity = rotationVelocity;
    }

    velocity *= Strength * Scale;
    float travel = length(velocity * InSize.y);
    if (travel < 0.5) {
        fragColor = src;
        return;
    }
    if (travel > MaxRadius) {
        velocity *= MaxRadius / travel;
    }

    vec3 camera = vec3(CamX, CamY, CamZ);
    float hereDistance = emptyDepth(depth) ? SKY_DISTANCE
            : distance(worldPos(texCoord, depth), camera);

    // Recompute after the clamp above: the tap count has to follow the length actually sampled, not the
    // length the camera asked for.
    travel = length(velocity * InSize.y);

    // How many taps this pixel needs, derived from the length actually travelled: one tap per
    // PIXELS_PER_TAP, clamped to the floor and the ceiling. A fixed count thinned out as the smear grew
    // (32 px over 10 taps is a step every 3.2 px, which shows as a banded edge), and a slow turn paid
    // for taps it could not use.
    int taps = int(clamp(ceil(travel / PIXELS_PER_TAP), float(MIN_TAPS), float(MAX_TAPS)));

    // Per-pixel jitter, in [-0.5, 0.5).
    //
    // Fixed steps land on exactly the same positions in every pixel and every frame, so taps that
    // differ by less than one step all average the same texels - which is what a visible band or a
    // stepped edge along the blur is. Offsetting each pixel's sample set turns that regular grid into
    // what reads as a continuous smear, and it costs one hash: the tap count is unchanged.
    //
    // The offset stays inside one step (it is divided by taps below) and the tap positions are
    // symmetric about zero, so no tap can leave the [-0.5, 0.5] span the velocity covers. A one-sided
    // offset was needed only by the old one-sided tap layout, and would bias this one along the motion.
    float jitter = hash(texCoord * InSize) - 0.5;

    // Taps are spread symmetrically about the centre pixel (t in [-0.5, 0.5]) with a triangular weight:
    // 1 at the centre falling to 0 at both ends.
    //
    // This is the half that decides whether the result reads as a smear or as a doubled image. The old
    // one-sided walk (t from 0 to 1, weights 1.0 down to 0.5) shifted the image along the motion vector
    // - it looked like a ghost of the scene displaced, not blurred - and the weight barely decayed, so
    // the displaced copy kept most of its contrast. Symmetric is what a shutter smear looks like.
    //
    // The centre is included as an ordinary tap rather than seeded separately: seeding it would add a
    // second centre sample whenever the taps happen to straddle t = 0, which is a visible hot spot.
    vec3 sum = vec3(0.0);
    float weightSum = 0.0;
    for (int i = 0; i < taps; i++) {
        float t = (float(i) + 0.5 + jitter) / float(taps) - 0.5;
        float w = 1.0 - abs(t) * 2.0;
        if (w <= 0.0) {
            continue;
        }
        vec2 uv = texCoord + velocity * t;
        float tapDepth = rawDepth(uv);
        // Only average taps that live on the same piece of world, or a foreground object gets smeared
        // over the background it passes in front of. The test is on the *distance from the camera*.
        //
        // It used to be on the distance between the two reconstructed world positions, which looks
        // equivalent and is not: along the blur segment a pixel legitimately sweeps across the scene,
        // so at any real distance the reconstructed point moves much further than the object is thick
        // (a 32 px sweep at 100 blocks is a ~4 block world displacement locally). Every tap was
        // therefore rejected, the weighted sum fell back to the untouched centre pixel, and the result
        // was a pass that ran, computed correct velocities, and changed nothing at all on anything far
        // away - while the first-person hand, a couple of blocks from the camera, passed the test and
        // was the only thing that visibly blurred.
        //
        // The rejection is a *weight*, not a skip. Dropping the tap outright made the number of samples
        // averaged differ per pixel - zero to all of them - so wherever depth changes quickly across the
        // screen (a walkway seen at an angle, steps, foliage) the result averaged fewer texels than its
        // neighbours: visible as banding and speckle, and it flickered because which taps survived
        // changed every frame. Fading the weight to zero keeps the correct "do not smear foreground over
        // background" behaviour while leaving every pixel an equally weighted average.
        float tapDistance = emptyDepth(tapDepth) ? SKY_DISTANCE
                : distance(worldPos(uv, tapDepth), camera);
        float tolerance = max(1.0, hereDistance * 0.15);
        w *= 1.0 - smoothstep(tolerance, tolerance * 2.0, abs(tapDistance - hereDistance));
        if (w <= 0.0) {
            continue;
        }
        // textureLod with an explicit level: the loop's UVs diverge, and an implicit derivative there
        // picks a mip level that depends on the implementation - which samples a blurred-down image
        // exactly along the smear, the one place it must not.
        sum += textureLod(InSampler, uv, 0.0).rgb * w;
        weightSum += w;
    }

    fragColor = weightSum > 0.0 ? vec4(sum / weightSum, src.a) : src;
}
