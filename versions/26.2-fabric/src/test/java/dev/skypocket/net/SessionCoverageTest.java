package dev.skypocket.net;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the session-reset wiring for stateful tracker classes. The list is the contract: each
 * class must implement SessionScoped and register itself at client init.
 */
class SessionCoverageTest {
    private static final List<String> REQUIRED = List.of(
            "skyblock/BlazeDaggers.java",
            "skyblock/slayer/BlazeSlayerHelper.java",
            "diagnostics/BlazeCapture.java",
            "skyblock/TabListText.java",
            "skyblock/mining/CommissionTracker.java",
            "skyblock/mining/MiningAbilityEvents.java",
            "skyblock/mining/MiningAbilityTracker.java",
            "skyblock/mining/MiningSpeedTracker.java",
            "skyblock/mining/MiningBreakTracker.java",
            "skyblock/ItemPickupTracker.java",
            "skyblock/DamageSplashCompactor.java",
            "skyblock/fishing/HotspotTracker.java",
            "net/PingMonitor.java",
            "render/world/TpsEstimator.java",
            "tooltip/TooltipScroller.java",
            "chat/ChatCompactor.java",
            "skyblock/slayer/SlayerNametagTracker.java",
            "skyblock/slayer/SpiderSlayerHelper.java",
            "skyblock/slayer/WolfSlayerHelper.java",
            "skyblock/slayer/EndermanSlayerHelper.java");

    @Test
    void statefulTrackersDeclareAndRegisterSessionScoped() throws IOException {
        Path local = Path.of("src/main/java/dev/skypocket");
        Path sibling = Path.of("..", "26.2-fabric", "src", "main", "java", "dev", "skypocket");
        Path sourceRoot = Files.isDirectory(local) ? local : sibling;
        assertTrue(Files.isDirectory(sourceRoot), "source tree not found: " + sourceRoot.toAbsolutePath());

        for (String relative : REQUIRED) {
            String source = Files.readString(sourceRoot.resolve(relative));
            assertTrue(source.contains("implements ClientSession.SessionScoped"),
                    relative + " must implement ClientSession.SessionScoped");
            assertTrue(source.contains("ClientSession.register"),
                    relative + " must register itself with ClientSession");
        }
    }
}
