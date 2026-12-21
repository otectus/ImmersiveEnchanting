package com.otectus.immersiveenchantment.network;

import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import javax.annotation.Nullable;
import java.util.function.BiConsumer;

/**
 * Small, purpose-specific packets. Clients report table transfers, which offer they committed, and their key inputs;
 * the server owns inventory validation, the plan, the score and the result. No packet from a client carries a score
 * or an item.
 */
public final class ModNetwork {
    public static final String VERSION = "3";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(ImmersiveEnchantment.id("main"),
            () -> VERSION, VERSION::equals, VERSION::equals);

    /** Test hook: receives every server-to-client message sent to a fake player (automated tests only). */
    public static volatile BiConsumer<ServerPlayer, Object> fakePlayerSink;

    public static void register() {
        int id = 0;
        // Client -> server
        CHANNEL.messageBuilder(StartRitualC2S.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(StartRitualC2S::encode).decoder(StartRitualC2S::decode).consumerMainThread(StartRitualC2S::handle).add();
        CHANNEL.messageBuilder(RitualInputBatchC2S.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(RitualInputBatchC2S::encode).decoder(RitualInputBatchC2S::decode).consumerMainThread(RitualInputBatchC2S::handle).add();
        CHANNEL.messageBuilder(RitualCancelC2S.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(RitualCancelC2S::encode).decoder(RitualCancelC2S::decode).consumerMainThread(RitualCancelC2S::handle).add();
        CHANNEL.messageBuilder(TableTransferC2S.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(TableTransferC2S::encode).decoder(TableTransferC2S::decode).consumerMainThread(TableTransferC2S::handle).add();
        // Server -> client
        CHANNEL.messageBuilder(RitualStartedS2C.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(RitualStartedS2C::encode).decoder(RitualStartedS2C::decode).consumerMainThread(RitualStartedS2C::handle).add();
        CHANNEL.messageBuilder(RitualResolvedS2C.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(RitualResolvedS2C::encode).decoder(RitualResolvedS2C::decode).consumerMainThread(RitualResolvedS2C::handle).add();
        CHANNEL.messageBuilder(RitualAbortedS2C.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(RitualAbortedS2C::encode).decoder(RitualAbortedS2C::decode).consumerMainThread(RitualAbortedS2C::handle).add();
        CHANNEL.messageBuilder(OfferDifficultyS2C.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(OfferDifficultyS2C::encode).decoder(OfferDifficultyS2C::decode).consumerMainThread(OfferDifficultyS2C::handle).add();
        CHANNEL.messageBuilder(TableContextS2C.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TableContextS2C::encode).decoder(TableContextS2C::decode).consumerMainThread(TableContextS2C::handle).add();
        CHANNEL.messageBuilder(TablePageUpdateS2C.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TablePageUpdateS2C::encode).decoder(TablePageUpdateS2C::decode).consumerMainThread(TablePageUpdateS2C::handle).add();
        CHANNEL.messageBuilder(TableTransferResultS2C.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TableTransferResultS2C::encode).decoder(TableTransferResultS2C::decode).consumerMainThread(TableTransferResultS2C::handle).add();
        CHANNEL.messageBuilder(TableDisplaySyncS2C.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TableDisplaySyncS2C::encode).decoder(TableDisplaySyncS2C::decode).consumerMainThread(TableDisplaySyncS2C::handle).add();
        CHANNEL.messageBuilder(TableDisplayFinishS2C.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(TableDisplayFinishS2C::encode).decoder(TableDisplayFinishS2C::decode).consumerMainThread(TableDisplayFinishS2C::handle).add();
    }

    public static void sendTo(ServerPlayer player, Object message) {
        if (player instanceof FakePlayer) {
            BiConsumer<ServerPlayer, Object> sink = fakePlayerSink;
            if (sink != null) sink.accept(player, message);
            return;
        }
        if (player.connection == null) return;
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), message);
    }

    /** Sends a sanitized public visual packet to players tracking {@code pos} within {@code maxRange} blocks. */
    public static void sendToNearby(ServerLevel level, BlockPos pos, double maxRange, @Nullable ServerPlayer exclude, Object message) {
        double maxDistSq = maxRange * maxRange;
        double cx = pos.getX() + 0.5, cy = pos.getY() + 0.5, cz = pos.getZ() + 0.5;
        for (ServerPlayer p : level.players()) {
            if (p == exclude) continue;
            if (p.distanceToSqr(cx, cy, cz) <= maxDistSq) {
                sendTo(p, message);
            }
        }
    }

    public static void sendToServer(Object message) {
        CHANNEL.sendToServer(message);
    }

    private ModNetwork() {}
}
