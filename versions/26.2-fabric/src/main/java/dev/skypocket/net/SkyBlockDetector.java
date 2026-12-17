package dev.skypocket.net;

import dev.skypocket.config.ConfigManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;

import java.net.SocketAddress;
import java.util.Locale;

/**
 * Detects whether the client is currently connected to Hypixel SkyBlock, and gates
 * SkyBlock-only modules accordingly.
 *
 * <p>Detection is lightweight and self-contained: Hypixel is recognized by the
 * current server address, and SkyBlock by the sidebar objective's "SKYBLOCK" title.
 * SkyBlock-only modules should wrap their effect in {@link #isActive()} so they
 * only run in SkyBlock when the "SkyBlock modules only in SkyBlock" setting is on.
 */
public final class SkyBlockDetector {
    private static SidebarSnapshot lastSidebar;
    private static boolean lastSidebarMatch;
    private SkyBlockDetector() {
    }

    /** Whether a SkyBlock-only module should run right now: always true unless the
     *  "SkyBlock modules only in SkyBlock" setting is on and we're not on SkyBlock. */
    public static boolean isActive() {
        return !ConfigManager.get().skyBlockModulesOnly || isOnSkyBlock();
    }

    /** True when connected to any Hypixel server. */
    public static boolean isOnHypixel() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null) {
            return false;
        }
        // Prefer the server-list entry (human-readable ip), then fall back to the
        // live socket address (covers direct connections).
        ServerData server = mc.getConnection().getServerData();
        if (server != null && isHypixelAddress(server.ip)) {
            return true;
        }
        SocketAddress addr = mc.getConnection().getConnection().getRemoteAddress();
        return addr != null && isHypixelAddress(addr.toString());
    }

    /**
     * True when the sidebar identifies SkyBlock. The old version required a Hypixel server address
     * first, so a proxy address or a non-Hypixel SkyBlock server made the gate reject every
     * SkyBlock module even though the sidebar clearly said SKYBLOCK.
     */
    public static boolean isOnSkyBlock() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return false;
        }
        SidebarSnapshot sidebar = SidebarSnapshot.read(mc);
        if (sidebar != lastSidebar) {
            lastSidebar = sidebar;
            lastSidebarMatch = matchesSkyBlock(sidebar);
        }
        if (lastSidebarMatch) {
            return true;
        }
        // Last resort for servers whose address itself names SkyBlock but whose sidebar is hidden.
        String address = serverAddress();
        return address != null && address.toLowerCase(Locale.ROOT).contains("skyblock");
    }

    private static boolean matchesSkyBlock(SidebarSnapshot sidebar) {
        if (isSkyBlockLabel(sidebar.name()) || isSkyBlockLabel(sidebar.title())) {
            return true;
        }
        for (SidebarSnapshot.Row row : sidebar.rows()) {
            if (isSkyBlockLabel(row.display()) || containsAny(row.display(), "PURSE", "BITS", "GEMS")) {
                return true;
            }
        }
        return false;
    }

    private static boolean isSkyBlockLabel(String text) {
        return text != null && containsAny(text, "SKYBLOCK", "SKY BLOCK");
    }

    private static boolean containsAny(String text, String... needles) {
        if (text == null) {
            return false;
        }
        String upper = text.toUpperCase(Locale.ROOT);
        for (String needle : needles) {
            if (upper.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private static String serverAddress() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null) {
            return null;
        }
        ServerData server = mc.getConnection().getServerData();
        if (server != null && server.ip != null) {
            return server.ip;
        }
        SocketAddress addr = mc.getConnection().getConnection().getRemoteAddress();
        return addr == null ? null : addr.toString();
    }

    private static boolean isHypixelAddress(String address) {
        return address != null && address.toLowerCase(Locale.ROOT).contains("hypixel.net");
    }
}
