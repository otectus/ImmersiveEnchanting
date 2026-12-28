package com.otectus.immersiveenchantment.network;

import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import javax.annotation.Nullable;
import java.util.function.BiConsumer;

/**
 * Native NeoForge 1.21.1 payload networking. Clients report table transfers, which offer they committed, and their
 * key inputs; the server owns inventory validation, the plan, the score and the result. No packet from a client
 * carries a score or an item.
 */
public final class ModNetwork {
    public static final String VERSION = "3";

    /** Test hook: receives every server-to-client message sent to a fake player (automated tests only). */
    public static volatile BiConsumer<ServerPlayer, Object> fakePlayerSink;

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(ImmersiveEnchantment.MOD_ID).versioned(VERSION);
        // Client -> server
        registrar.playToServer(StartRitualC2S.TYPE, StartRitualC2S.STREAM_CODEC, StartRitualC2S::handle);
        registrar.playToServer(RitualInputBatchC2S.TYPE, RitualInputBatchC2S.STREAM_CODEC, RitualInputBatchC2S::handle);
        registrar.playToServer(RitualCancelC2S.TYPE, RitualCancelC2S.STREAM_CODEC, RitualCancelC2S::handle);
        registrar.playToServer(TableTransferC2S.TYPE, TableTransferC2S.STREAM_CODEC, TableTransferC2S::handle);
        // Server -> client
        registrar.playToClient(RitualStartedS2C.TYPE, RitualStartedS2C.STREAM_CODEC, RitualStartedS2C::handle);
        registrar.playToClient(RitualResolvedS2C.TYPE, RitualResolvedS2C.STREAM_CODEC, RitualResolvedS2C::handle);
        registrar.playToClient(RitualAbortedS2C.TYPE, RitualAbortedS2C.STREAM_CODEC, RitualAbortedS2C::handle);
        registrar.playToClient(OfferDifficultyS2C.TYPE, OfferDifficultyS2C.STREAM_CODEC, OfferDifficultyS2C::handle);
        registrar.playToClient(TableContextS2C.TYPE, TableContextS2C.STREAM_CODEC, TableContextS2C::handle);
        registrar.playToClient(TablePageUpdateS2C.TYPE, TablePageUpdateS2C.STREAM_CODEC, TablePageUpdateS2C::handle);
        registrar.playToClient(TableTransferResultS2C.TYPE, TableTransferResultS2C.STREAM_CODEC, TableTransferResultS2C::handle);
        registrar.playToClient(TableDisplaySyncS2C.TYPE, TableDisplaySyncS2C.STREAM_CODEC, TableDisplaySyncS2C::handle);
        registrar.playToClient(TableDisplayFinishS2C.TYPE, TableDisplayFinishS2C.STREAM_CODEC, TableDisplayFinishS2C::handle);
    }

    public static void sendTo(ServerPlayer player, CustomPacketPayload message) {
        if (player instanceof FakePlayer) {
            BiConsumer<ServerPlayer, Object> sink = fakePlayerSink;
            if (sink != null) sink.accept(player, message);
            return;
        }
        if (player.connection == null) return;
        PacketDistributor.sendToPlayer(player, message);
    }

    /** Sends a sanitized public visual packet to players tracking {@code pos} within {@code maxRange} blocks. */
    public static void sendToNearby(ServerLevel level, BlockPos pos, double maxRange, @Nullable ServerPlayer exclude,
                                    CustomPacketPayload message) {
        double maxDistSq = maxRange * maxRange;
        double cx = pos.getX() + 0.5, cy = pos.getY() + 0.5, cz = pos.getZ() + 0.5;
        for (ServerPlayer p : level.players()) {
            if (p == exclude) continue;
            if (p.distanceToSqr(cx, cy, cz) <= maxDistSq) {
                sendTo(p, message);
            }
        }
    }

    public static void sendToServer(CustomPacketPayload message) {
        PacketDistributor.sendToServer(message);
    }

    private ModNetwork() {}
}
