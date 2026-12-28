package com.otectus.immersiveenchantment.network;

import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import com.otectus.immersiveenchantment.client.ClientPacketHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/**
 * Coarse public finish or removal for an observed enchanting table. Reveals only whether magic bound or dissipated,
 * or that the table returned to idle — never the score band, weakened entries or costs.
 */
public record TableDisplayFinishS2C(UUID displayId, ResourceLocation dimension, BlockPos pos, int revision,
                                    Kind kind, ResourceLocation itemId, boolean hasFoil, int dyeColor)
        implements CustomPacketPayload {

    public static final Type<TableDisplayFinishS2C> TYPE = new Type<>(ImmersiveEnchantment.id("table_display_finish"));

    public static final StreamCodec<RegistryFriendlyByteBuf, TableDisplayFinishS2C> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), TableDisplayFinishS2C::decode);

    public enum Kind {
        APPLIED,
        UNBOUND,
        CLEARED;

        public static Kind byOrdinal(int ord) {
            Kind[] vals = values();
            return ord >= 0 && ord < vals.length ? vals[ord] : CLEARED;
        }
    }

    public ItemStack reconstructSafeStack() {
        return TableDisplaySyncS2C.reconstructSafe(itemId, hasFoil, dyeColor);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(TableDisplayFinishS2C msg, FriendlyByteBuf buf) {
        buf.writeUUID(msg.displayId);
        buf.writeResourceLocation(msg.dimension);
        buf.writeBlockPos(msg.pos);
        buf.writeVarInt(Math.max(0, msg.revision));
        buf.writeByte(msg.kind.ordinal());
        buf.writeResourceLocation(msg.itemId == null ? TableDisplaySyncS2C.EMPTY_ITEM : msg.itemId);
        buf.writeBoolean(msg.hasFoil);
        buf.writeInt(msg.dyeColor);
    }

    public static TableDisplayFinishS2C decode(FriendlyByteBuf buf) {
        UUID id = buf.readUUID();
        ResourceLocation dim = buf.readResourceLocation();
        BlockPos pos = buf.readBlockPos();
        int rev = Math.max(0, buf.readVarInt());
        Kind kind = Kind.byOrdinal(buf.readUnsignedByte());
        ResourceLocation itemId = buf.readResourceLocation();
        boolean foil = buf.readBoolean();
        int dye = buf.readInt();
        return new TableDisplayFinishS2C(id, dim, pos, rev, kind, itemId, foil, dye);
    }

    public static void handle(TableDisplayFinishS2C msg, IPayloadContext ctx) {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            ctx.enqueueWork(() -> ClientPacketHandler.onTableDisplayFinish(msg));
        }
    }
}
