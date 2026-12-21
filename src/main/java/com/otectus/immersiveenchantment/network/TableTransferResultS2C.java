package com.otectus.immersiveenchantment.network;

import com.otectus.immersiveenchantment.client.ClientPacketHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.util.UUID;
import java.util.function.Supplier;

/** Acknowledgement of a {@link TableTransferC2S} with the server's authoritative revision. */
public record TableTransferResultS2C(UUID openToken, int operationId, boolean accepted,
                                     @Nullable Component reason, int revision) {

    public static void encode(TableTransferResultS2C msg, FriendlyByteBuf buf) {
        buf.writeUUID(msg.openToken);
        buf.writeVarInt(msg.operationId);
        buf.writeBoolean(msg.accepted);
        buf.writeBoolean(msg.reason != null);
        if (msg.reason != null) buf.writeComponent(msg.reason);
        buf.writeVarInt(Math.max(0, msg.revision));
    }

    public static TableTransferResultS2C decode(FriendlyByteBuf buf) {
        UUID token = buf.readUUID();
        int opId = buf.readVarInt();
        boolean accepted = buf.readBoolean();
        Component reason = buf.readBoolean() ? buf.readComponent() : null;
        int revision = Math.max(0, buf.readVarInt());
        return new TableTransferResultS2C(token, opId, accepted, reason, revision);
    }

    public static void handle(TableTransferResultS2C msg, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.onTableTransferResult(msg));
    }
}
