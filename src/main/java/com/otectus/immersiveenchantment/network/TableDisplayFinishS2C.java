package com.otectus.immersiveenchantment.network;

import com.otectus.immersiveenchantment.client.ClientPacketHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Coarse public finish or removal for an observed enchanting table. Reveals only whether magic bound or dissipated,
 * or that the table returned to idle — never the score band, weakened entries or costs.
 */
public record TableDisplayFinishS2C(UUID displayId, ResourceLocation dimension, BlockPos pos, int revision,
                                    Kind kind, ResourceLocation itemId, boolean hasFoil, int dyeColor) {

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
        if (TableDisplaySyncS2C.EMPTY_ITEM.equals(itemId)) return ItemStack.EMPTY;
        Item item = BuiltInRegistries.ITEM.get(itemId);
        if (item == Items.AIR) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(item);
        if (dyeColor >= 0 && stack.getItem() instanceof net.minecraft.world.item.DyeableLeatherItem dyeable) {
            dyeable.setColor(stack, dyeColor);
        }
        return stack;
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

    public static void handle(TableDisplayFinishS2C msg, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.onTableDisplayFinish(msg));
    }
}
