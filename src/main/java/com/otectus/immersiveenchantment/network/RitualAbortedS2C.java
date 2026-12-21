package com.otectus.immersiveenchantment.network;

import com.otectus.immersiveenchanting.api.AbortReason;
import com.otectus.immersiveenchantment.client.ClientPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * The ritual did not start, or ended without an outcome, and nothing was charged. {@code sessionId} is null when no
 * session was created. {@code requestId} echoes pre-session request correlation so stale refusals never dismiss newer
 * attempts.
 */
public record RitualAbortedS2C(@Nullable UUID sessionId, int containerId, AbortReason reason,
                               @Nullable Component detail, int requestId) {

    public RitualAbortedS2C(@Nullable UUID sessionId, int containerId, AbortReason reason) {
        this(sessionId, containerId, reason, null, 0);
    }

    public RitualAbortedS2C(@Nullable UUID sessionId, int containerId, AbortReason reason, @Nullable Component detail) {
        this(sessionId, containerId, reason, detail, 0);
    }

    public static void encode(RitualAbortedS2C msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.sessionId != null);
        if (msg.sessionId != null) buf.writeUUID(msg.sessionId);
        buf.writeVarInt(msg.containerId);
        buf.writeVarInt(msg.reason.ordinal());
        buf.writeBoolean(msg.detail != null);
        if (msg.detail != null) buf.writeComponent(msg.detail);
        buf.writeVarInt(msg.requestId);
    }

    public static RitualAbortedS2C decode(FriendlyByteBuf buf) {
        UUID id = buf.readBoolean() ? buf.readUUID() : null;
        int containerId = buf.readVarInt();
        AbortReason reason = AbortReason.byOrdinal(buf.readVarInt());
        Component detail = buf.readBoolean() ? buf.readComponent() : null;
        int requestId = buf.readVarInt();
        return new RitualAbortedS2C(id, containerId, reason, detail, requestId);
    }

    public static void handle(RitualAbortedS2C msg, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.onAborted(msg));
    }
}
