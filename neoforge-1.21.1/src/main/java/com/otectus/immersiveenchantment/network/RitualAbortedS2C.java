package com.otectus.immersiveenchantment.network;

import com.otectus.immersiveenchanting.api.AbortReason;
import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import com.otectus.immersiveenchantment.client.ClientPacketHandler;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * The ritual did not start, or ended without an outcome, and nothing was charged. {@code sessionId} is null when no
 * session was created. {@code requestId} echoes pre-session request correlation so stale refusals never dismiss newer
 * attempts.
 */
public record RitualAbortedS2C(@Nullable UUID sessionId, int containerId, AbortReason reason,
                               @Nullable Component detail, int requestId) implements CustomPacketPayload {

    public static final Type<RitualAbortedS2C> TYPE = new Type<>(ImmersiveEnchantment.id("ritual_aborted"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RitualAbortedS2C> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), RitualAbortedS2C::decode);

    public RitualAbortedS2C(@Nullable UUID sessionId, int containerId, AbortReason reason) {
        this(sessionId, containerId, reason, null, 0);
    }

    public RitualAbortedS2C(@Nullable UUID sessionId, int containerId, AbortReason reason, @Nullable Component detail) {
        this(sessionId, containerId, reason, detail, 0);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(RitualAbortedS2C msg, RegistryFriendlyByteBuf buf) {
        buf.writeBoolean(msg.sessionId != null);
        if (msg.sessionId != null) buf.writeUUID(msg.sessionId);
        buf.writeVarInt(msg.containerId);
        buf.writeVarInt(msg.reason.ordinal());
        buf.writeBoolean(msg.detail != null);
        if (msg.detail != null) ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, msg.detail);
        buf.writeVarInt(msg.requestId);
    }

    public static RitualAbortedS2C decode(RegistryFriendlyByteBuf buf) {
        UUID id = buf.readBoolean() ? buf.readUUID() : null;
        int containerId = buf.readVarInt();
        AbortReason reason = AbortReason.byOrdinal(buf.readVarInt());
        Component detail = buf.readBoolean() ? ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf) : null;
        int requestId = buf.readVarInt();
        return new RitualAbortedS2C(id, containerId, reason, detail, requestId);
    }

    public static void handle(RitualAbortedS2C msg, IPayloadContext ctx) {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            ctx.enqueueWork(() -> ClientPacketHandler.onAborted(msg));
        }
    }
}
