package com.otectus.immersiveenchantment.network;

import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import com.otectus.immersiveenchantment.session.TableContextService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/**
 * Validated hands-on placement, retrieval, or extra table-action intent from the owning player.
 * Never carries an ItemStack; the server derives exact source, destination and legal quantity from real slots.
 */
public record TableTransferC2S(UUID openToken, int revision, int operationId, Verb verb, int playerSlot,
                               int actionButtonId) implements CustomPacketPayload {

    public static final Type<TableTransferC2S> TYPE = new Type<>(ImmersiveEnchantment.id("table_transfer"));

    public static final StreamCodec<RegistryFriendlyByteBuf, TableTransferC2S> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), TableTransferC2S::decode);

    public enum Verb {
        PLACE_TARGET,
        SWAP_TARGET,
        TAKE_TARGET,
        SEAT_FUEL_TO_THREE,
        SEAT_FUEL_ONE,
        SEAT_FUEL_STACK,
        TAKE_FUEL_ONE,
        TAKE_FUEL_ALL,
        TABLE_ACTION;

        public static Verb byOrdinal(int ord) {
            Verb[] vals = values();
            return ord >= 0 && ord < vals.length ? vals[ord] : null;
        }
    }

    public static TableTransferC2S slotOp(UUID openToken, int revision, int operationId, Verb verb, int playerSlot) {
        return new TableTransferC2S(openToken, revision, operationId, verb, playerSlot, -1);
    }

    public static TableTransferC2S action(UUID openToken, int revision, int operationId, int buttonId) {
        return new TableTransferC2S(openToken, revision, operationId, Verb.TABLE_ACTION, -1, buttonId);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(TableTransferC2S msg, FriendlyByteBuf buf) {
        buf.writeUUID(msg.openToken);
        buf.writeVarInt(msg.revision);
        buf.writeVarInt(msg.operationId);
        buf.writeByte(msg.verb == null ? 255 : msg.verb.ordinal());
        buf.writeVarInt(msg.playerSlot);
        buf.writeVarInt(msg.actionButtonId);
    }

    public static TableTransferC2S decode(FriendlyByteBuf buf) {
        UUID token = buf.readUUID();
        int revision = buf.readVarInt();
        int opId = buf.readVarInt();
        Verb verb = Verb.byOrdinal(buf.readUnsignedByte());
        int playerSlot = buf.readVarInt();
        int actionBtn = buf.readVarInt();
        return new TableTransferC2S(token, revision, opId, verb, playerSlot, actionBtn);
    }

    public static void handle(TableTransferC2S msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) {
                TableContextService.handleTransfer(player, msg);
            }
        });
    }
}
