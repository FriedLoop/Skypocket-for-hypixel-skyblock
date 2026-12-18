package dev.skypocket.skyblock.slayer;

import dev.skypocket.chat.ChatText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Shared, package-private rules for binding Hypixel slayer labels to their entities and owners.
 *
 * <p>The name stand and the entity it names are spawned together, and the entity is at
 * {@code stand.id - 1}. That is the primary rule; geometry is only a fallback when exactly one valid
 * candidate exists. Owner lines are separate stands and their IDs are not at a fixed offset; a
 * single nearby owner line binds immediately. When several owner lines are close (overlapping
 * spawns), the owner is left unknown until the nearest line is clearly separated from the runner-up,
 * then the nearest line is used. This delays only owner resolution; body binding and tracking keep
 * working.
 *
 * <p>Health is deliberately absent from this class: at spawn the client entity still carries a
 * placeholder health value, so health cannot identify the body or its owner.
 */
final class SlayerLabelBinding {

    private static final Pattern OWNER = Pattern.compile("^(?<owner>.+?)'s SLAYER BOSS$");
    private static final double BOX_REACH = 1.0;
    private static final double OWNER_REACH_SIDE = 1.0;
    private static final double OWNER_REACH_UP = 1.5;
    /**
     * Minimum distance advantage the nearest owner line must have over the second one before an
     * ambiguous overlap is resolved. A boss's owner line sits near its own name stand, so two
     * overlapping spawns resolve as soon as they separate by roughly this much.
     */
    private static final double OWNER_SEPARATION_MARGIN = 0.5;

    private SlayerLabelBinding() {
    }

    /**
     * Resolves the entity named by a stand: {@code stand.id - 1} first, otherwise one unique nearby
     * candidate. Returns null when the binding would require guessing.
     */
    static Entity resolveBody(Entity stand, Predicate<Entity> valid) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || stand == null) {
            return null;
        }
        Entity below = level.getEntity(stand.getId() - 1);
        if (below != null && !below.isRemoved() && valid.test(below)) {
            return below;
        }
        AABB box = stand.getBoundingBox().inflate(0.0, BOX_REACH, 0.0);
        List<Entity> candidates = level.getEntities(stand, box,
                e -> !e.isRemoved() && valid.test(e));
        return candidates.size() == 1 ? candidates.get(0) : null;
    }

    /**
     * Resolves owner names for a batch of name stands.
     *
     * <p>A stand with one nearby owner line takes it directly. When several owner lines are nearby
     * (two bosses spawned at the same spot), no ID order is assumed: the owner stays unresolved until
     * the nearest candidate is separated from the second one, then that nearest line is used.
     */
    static Map<Entity, String> resolveOwners(ClientLevel level, Collection<Entity> nameStands) {
        Map<Entity, String> resolved = new HashMap<>();
        if (level == null) {
            return resolved;
        }
        Set<Entity> uniqueStands = new LinkedHashSet<>();
        for (Entity stand : nameStands) {
            if (stand != null && !stand.isRemoved()) {
                uniqueStands.add(stand);
            }
        }
        for (Entity stand : uniqueStands) {
            String owner = resolveOwnerByGeometry(level, stand);
            if (owner != null) {
                resolved.put(stand, owner);
            }
        }
        return resolved;
    }

    /**
     * Single-stand owner lookup for hot render paths: only an unambiguous nearby owner line counts.
     */
    static String ownerNear(ClientLevel level, Entity stand) {
        return level == null || stand == null ? null : resolveOwnerByGeometry(level, stand);
    }

    private static String resolveOwnerByGeometry(ClientLevel level, Entity stand) {
        List<Entity> lines = ownerLinesNear(level, stand);
        if (lines.isEmpty()) {
            return null;
        }
        if (lines.size() == 1) {
            return ownerInLine(textOf(lines.get(0)));
        }
        Entity nearest = null;
        Entity second = null;
        double nearestSq = Double.MAX_VALUE;
        double secondSq = Double.MAX_VALUE;
        for (Entity line : lines) {
            double distance = line.distanceToSqr(stand);
            if (distance < nearestSq) {
                second = nearest;
                secondSq = nearestSq;
                nearest = line;
                nearestSq = distance;
            } else if (distance < secondSq) {
                second = line;
                secondSq = distance;
            }
        }
        if (nearest == null || second == null) {
            return null;
        }
        if (Math.sqrt(secondSq) - Math.sqrt(nearestSq) < OWNER_SEPARATION_MARGIN) {
            return null;
        }
        return ownerInLine(textOf(nearest));
    }

    static String ownerInLine(String stripped) {
        if (stripped == null) {
            return null;
        }
        Matcher matcher = OWNER.matcher(stripped.trim());
        return matcher.matches() ? matcher.group("owner") : null;
    }

    static boolean isOwnedBy(String owner, String localPlayerName) {
        return owner != null && localPlayerName != null && owner.equalsIgnoreCase(localPlayerName);
    }

    static String textOf(Entity entity) {
        if (entity == null) {
            return null;
        }
        Component name;
        if (entity instanceof ArmorStand stand) {
            if (!stand.hasCustomName()) {
                return null;
            }
            name = stand.getCustomName();
        } else if (entity instanceof Display.TextDisplay display) {
            name = ((dev.skypocket.mixin.TextDisplayAccessor) display).sky$getText();
        } else {
            return null;
        }
        if (name == null) {
            return null;
        }
        return ChatText.formatted(name).replaceAll("\u00A7.", "");
    }

    private static List<Entity> ownerLinesNear(ClientLevel level, Entity stand) {
        List<Entity> lines = new ArrayList<>();
        if (ownerInLine(textOf(stand)) != null) {
            lines.add(stand);
        }
        AABB box = stand.getBoundingBox()
                .inflate(OWNER_REACH_SIDE, OWNER_REACH_UP, OWNER_REACH_SIDE);
        for (Entity near : level.getEntities(stand, box,
                e -> e instanceof ArmorStand || e instanceof Display.TextDisplay)) {
            if (near != stand && ownerInLine(textOf(near)) != null) {
                lines.add(near);
            }
        }
        return lines;
    }
}
