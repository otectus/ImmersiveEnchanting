package com.otectus.immersiveenchantment.network;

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

import javax.annotation.Nullable;
import java.util.UUID;

/** Acknowledgement of a {@link TableTransferC2S} with the server's authoritative revision. */
public record TableTransferResultS2C(UUID openToken, int operationId, boolean accepted,
                                     @Nullable Component reason, int revision) implements CustomPacketPayload {

    public static final Type<TableTransferResultS2C> TYPE = new Type<>(ImmersiveEnchantment.id("table_transfer_result"));

    public static final StreamCodec<RegistryFriendlyByteBuf, TableTransferResultS2C> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), TableTransferResultS2C::decode);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(TableTransferResultS2C msg, RegistryFriendlyByteBuf buf) {
        buf.writeUUID(msg.openToken);
        buf.writeVarInt(msg.operationId);
        buf.writeBoolean(msg.accepted);
        buf.writeBoolean(msg.reason != null);
        if (msg.reason != null) ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, msg.reason);
        buf.writeVarInt(Math.max(0, msg.revision));
    }

    public static TableTransferResultS2C decode(RegistryFriendlyByteBuf buf) {
        UUID token = buf.readUUID();
        int opId = buf.readVarInt();
        boolean accepted = buf.readBoolean();
        Component reason = buf.readBoolean() ? ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf) : null;
        int revision = Math.max(0, buf.readVarInt());
        return new TableTransferResultS2C(token, opId, accepted, reason, revision);
    }

    public static void handle(TableTransferResultS2C msg, IPayloadContext ctx) {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            ctx.enqueueWork(() -> ClientPacketHandler.onTableTransferResult(msg));
        }
    }
}
