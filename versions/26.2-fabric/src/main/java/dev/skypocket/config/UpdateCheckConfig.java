package dev.skypocket.config;

public final class UpdateCheckConfig implements ConfigSection {
    public boolean enabled = true;
    public String channel = "beta";
    public String platform = "auto";
    public boolean chatNotification = true;
    public boolean postUpdateNotification = true;
    public String ignoredVersion = "";

    @Override public void sanitize() {
        if (!"alpha".equals(channel) && !"stable".equals(channel)) channel = "beta";
        if (!"curseforge".equals(platform) && !"github".equals(platform)) platform = "auto";
        if (ignoredVersion == null) ignoredVersion = "";
    }
}
