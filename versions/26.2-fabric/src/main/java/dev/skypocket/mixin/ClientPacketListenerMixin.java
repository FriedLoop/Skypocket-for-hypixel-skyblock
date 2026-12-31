package dev.skypocket.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.skypocket.net.ClientSession;
import dev.skypocket.net.PingMonitor;
import dev.skypocket.net.SidebarSnapshot;
import dev.skypocket.render.world.TpsEstimator;
import dev.skypocket.skyblock.DamageSplashCompactor;
import dev.skypocket.skyblock.TabListText;
import dev.skypocket.skyblock.fishing.HotspotTracker;
import dev.skypocket.skyblock.mining.MiningBreakTracker;
import dev.skypocket.skyblock.slayer.EndermanSlayerHelper;
import dev.skypocket.diagnostics.BlazeCapture;
import dev.skypocket.skyblock.BlazeDaggers;
import dev.skypocket.skyblock.slayer.BlazeSlayerHelper;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.network.protocol.game.ClientboundTabListPacket;
import net.minecraft.network.protocol.ping.ClientboundPongResponsePacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Feeds the server's game time into {@link TpsEstimator} for the multiplayer TPS
 * estimate. Each time-sync packet carries the server's authoritative game time.
 *
 * <p>Probe: 网络包跟踪器
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {

    @Inject(method = "handleSetTime", at = @At("HEAD"), require = 0)
    private void sky$onSetTime(ClientboundSetTimePacket packet, CallbackInfo ci) {
        TpsEstimator.onServerTime(packet.gameTime());
    }

    @Inject(method = "handlePongResponse", at = @At("HEAD"), require = 0)
    private void sky$onPong(ClientboundPongResponsePacket packet, CallbackInfo ci) {
        PingMonitor.onPong(packet);
    }

    /**
     * Feeds every received particle into {@link HotspotTracker} for the fishing
     * hotspot ring-radius estimation. TAIL (not HEAD) guarantees main-thread
     * execution: the handler begins with the same-thread check, which throws on the
     * network thread and skips everything after it.
     */
    @Inject(method = "handleParticleEvent", at = @At("TAIL"), require = 0)
    private void sky$onParticle(ClientboundLevelParticlesPacket packet, CallbackInfo ci) {
//#if MC>=260300
        // 26.3 made the packet a record: the accessors lost their get- prefix.
        String type = BuiltInRegistries.PARTICLE_TYPE.getKey(packet.particle().getType()).toString();
        HotspotTracker.onParticle(packet.x(), packet.y(), packet.z(), type);
        if (BlazeCapture.active()) BlazeCapture.particle(type, packet.x(), packet.y(), packet.z(),
                packet.count(), packet.xDist(), packet.yDist(), packet.zDist(), packet.particle());
//#else
        String type = BuiltInRegistries.PARTICLE_TYPE.getKey(packet.getParticle().getType()).toString();
        HotspotTracker.onParticle(packet.getX(), packet.getY(), packet.getZ(), type);
        if (BlazeCapture.active()) BlazeCapture.particle(type, packet.getX(), packet.getY(), packet.getZ(),
                packet.getCount(), packet.getXDist(), packet.getYDist(), packet.getZDist(), packet.getParticle());
//#endif
    }

    @Inject(method = "handleSoundEvent", at = @At("TAIL"), require = 0)
    private void sky$captureSound(ClientboundSoundPacket packet, CallbackInfo ci) {
        BlazeCapture.sound(packet);
    }

    @Inject(method = "setTitleText", at = @At("TAIL"), require = 0)
    private void sky$captureTitle(ClientboundSetTitleTextPacket packet, CallbackInfo ci) {
        BlazeCapture.title("title", packet.text());
    }

    @Inject(method = "setSubtitleText", at = @At("TAIL"), require = 0)
    private void sky$captureSubtitle(ClientboundSetSubtitleTextPacket packet, CallbackInfo ci) {
        BlazeCapture.title("subtitle", packet.text());
        BlazeDaggers.subtitle(packet.text());
    }

    /**
     * Authoritative block changes: the server confirming a mined block is gone.
     * TAIL on purpose (main thread, and the packet is still readable for both kinds).
     */
    @Inject(method = "handleBlockUpdate", at = @At("TAIL"), require = 0)
    private void sky$onBlockUpdate(ClientboundBlockUpdatePacket packet, CallbackInfo ci) {
        EndermanSlayerHelper.onBlockChange(packet.getPos(), packet.getBlockState());
        BlazeCapture.block(packet.getPos(), packet.getBlockState());
        BlazeSlayerHelper.block(packet.getPos(), packet.getBlockState());
        MiningBreakTracker.onServerBlockChange(packet.getPos(), sky$blockId(packet.getBlockState()));
    }

    @Inject(method = "handleChunkBlocksUpdate", at = @At("TAIL"), require = 0)
    private void sky$onChunkBlocksUpdate(ClientboundSectionBlocksUpdatePacket packet, CallbackInfo ci) {
        packet.runUpdates((pos, state) -> {
            EndermanSlayerHelper.onBlockChange(pos, state);
            BlazeCapture.block(pos, state);
            BlazeSlayerHelper.block(pos, state);
            MiningBreakTracker.onServerBlockChange(pos, sky$blockId(state));
        });
    }

    /** Keeps the tab header/footer text (Hypixel renders its "Stats:" block there). */
    @Inject(method = "handleTabListCustomisation", at = @At("TAIL"), require = 0)
    private void sky$onTabListCustomisation(ClientboundTabListPacket packet, CallbackInfo ci) {
        TabListText.onTabList(packet.header(), packet.footer());
    }

    @Inject(method = "handlePlayerInfoUpdate", at = @At("TAIL"))
    private void sky$onTabEntriesChanged(ClientboundPlayerInfoUpdatePacket packet, CallbackInfo ci) {
        if (packet.actions().contains(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME)
                || packet.actions().contains(ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER)) {
            for (ClientboundPlayerInfoUpdatePacket.Entry entry : packet.entries()) {
                TabListText.onPlayerTextUpdated(entry.profileId());
            }
        }
    }

    @Inject(method = "handlePlayerInfoRemove", at = @At("TAIL"))
    private void sky$onTabEntriesRemoved(ClientboundPlayerInfoRemovePacket packet, CallbackInfo ci) {
        TabListText.onPlayersRemoved(packet.profileIds());
    }

    @Inject(method = "handleSetScore", at = @At("TAIL"))
    private void sky$onSidebarScoreChanged(ClientboundSetScorePacket packet, CallbackInfo ci) {
        SidebarSnapshot.onScoreUpdated(packet.objectiveName(), packet.owner());
    }

    @Inject(method = "handleSetPlayerTeamPacket", at = @At("TAIL"))
    private void sky$onSidebarTeamChanged(ClientboundSetPlayerTeamPacket packet, CallbackInfo ci) {
        if (packet.getParameters().isPresent()) {
            SidebarSnapshot.onTeamUpdated(packet.getName());
        }
    }

    // Same-dimension transfers can replace a live player without replacing the ClientLevel.
    // This invocation runs after the handler's main-thread check and before the player is replaced.
    @Inject(method = "handleRespawn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;isDeadOrDying()Z"))
    private void sky$onInPlaceTransfer(ClientboundRespawnPacket packet, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.player != null && !mc.player.isDeadOrDying()
                && mc.level.dimension().equals(packet.commonPlayerSpawnInfo().dimension())) {
            ClientSession.resetLevel("in-place player transfer");
        }
    }

    private static String sky$blockId(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    }
    @Inject(method = "handleSetEntityData", at = @At("TAIL"), require = 0)
    private void sky$onEntityData(ClientboundSetEntityDataPacket packet, CallbackInfo ci) {
        DamageSplashCompactor.onEntityData(packet);
    }

    // Observe both sides of one metadata packet, including carry changes within one tick.
    @WrapOperation(method = "handleSetEntityData", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/syncher/SynchedEntityData;assignValues(Ljava/util/List;)V"))
    private void sky$watchBeacon(SynchedEntityData data, List<SynchedEntityData.DataValue<?>> values,
                                 Operation<Void> original, @Local Entity entity) {
        BlockState before = entity instanceof EnderMan boss ? boss.getCarriedBlock() : null;
        original.call(data, values);
        if (before != null && before.is(Blocks.BEACON)
                && entity instanceof EnderMan boss && boss.getCarriedBlock() == null) {
            EndermanSlayerHelper.onBeaconThrown(boss);
        }
    }

    @Inject(method = "handleAddEntity", at = @At("TAIL"))
    private void sky$onStandSpawn(ClientboundAddEntityPacket packet, CallbackInfo ci) {
        if (packet.getType() == EntityTypes.ARMOR_STAND) {
            EndermanSlayerHelper.onStandSpawn(packet);
            dev.skypocket.skyblock.slayer.SpiderSlayerHelper.onStandSpawn(packet);
        }
    }

    @Inject(method = "handleSetEquipment", at = @At("TAIL"))
    private void sky$watchGlyphStand(ClientboundSetEquipmentPacket packet, CallbackInfo ci) {
        var level = Minecraft.getInstance().level;
        if (level == null || !(level.getEntity(packet.getEntity()) instanceof ArmorStand stand)) return;
        for (var slot : packet.getSlots()) {
            if (slot.getFirst() == EquipmentSlot.HEAD) {
                if (slot.getSecond().is(Items.BEACON)) EndermanSlayerHelper.onBeaconEquipped(stand);
                break;
            }
        }
    }
}
