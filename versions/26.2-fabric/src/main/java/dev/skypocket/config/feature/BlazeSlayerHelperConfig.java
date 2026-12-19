package dev.skypocket.config.feature;

import dev.skypocket.config.ConfigSection;
import dev.skypocket.util.ColorUtil;

public final class BlazeSlayerHelperConfig implements ConfigSection {
    public boolean enabled;
    public boolean quaziiLaser, hideQuaziiBeam;
    public int quaziiLaserColor = 0x99ff7043;
    public boolean dagger = true, switchWeapon = true, switchMode = true, icon = true, keys = true;
    public boolean hits = true, hideCorrect = true, switchSound, hitBar;
    public boolean marker = true, markerMode, immuneWarning, throughWalls = true;
    public int markerColor = 0xff67ff95;
    public boolean radar = true, bossRadar = true, immuneRadar, pillarRadar = true;
    public boolean pillar = true, pillarBox = true, pillarTimer = true, pillarHits = true;
    public boolean urgent = true, pillarSound = true;
    public int pillarColor = 0xffffa52e;
    public boolean pits = true, predict, pitTimer, underfoot = true, pitSound;
    public int warningColor = 0x99ffb326, dangerColor = 0xaaff3838;
    public boolean center = true;
    public int x = 100, y = 130;
    public float scale = 1;

    @Override
    public void sanitize() {
        x = ColorUtil.clamp(x, -100000, 100000);
        y = ColorUtil.clamp(y, -100000, 100000);
        scale = ColorUtil.clamp(scale, 0.25f, 6f);
    }
}
