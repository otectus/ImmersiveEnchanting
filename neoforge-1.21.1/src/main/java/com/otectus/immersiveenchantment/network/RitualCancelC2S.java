package com.otectus.immersiveenchantment.network;

import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import com.otectus.immersiveenchantment.session.RitualSessionManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** The player backed out. Free during the count-in; afterwards the ritual resolves as a failure. */
public record RitualCancelC2S(UUID sessionId) implements CustomPacketPayload {

    public static final Type<RitualCancelC2S> TYPE = new Type<>(ImmersiveEnchantment.id("ritual_cancel"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RitualCancelC2S> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), RitualCancelC2S::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(RitualCancelC2S msg, FriendlyByteBuf buf) {
        buf.writeUUID(msg.sessionId);
    }

    public static RitualCancelC2S decode(FriendlyByteBuf buf) {
        return new RitualCancelC2S(buf.readUUID());
    }

    public static void handle(RitualCancelC2S msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) {
                RitualSessionManager.cancel(player, msg.sessionId);
            }
        });
    }
}
