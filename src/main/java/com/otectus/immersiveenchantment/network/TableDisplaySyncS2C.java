package com.otectus.immersiveenchantment.network;

import com.otectus.immersiveenchantment.client.ClientPacketHandler;
import com.otectus.immersiveenchantment.table.TableFrame;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
 * Sanitized public visual state of an enchanting table in use, broadcast to nearby observers only.
 *
 * <p>Privacy contract: never carries operator identity, session id, enchantment plan, offer clues, fuel count,
 * timing inputs, note judgements, combo, failure cost or score. The visible item carries only its item registry id,
 * safe dye color (if applicable) and whether it already shimmers with foil — never NBT text, custom names or tags.
 */
public record TableDisplaySyncS2C(UUID displayId, ResourceLocation dimension, BlockPos pos, Direction facing,
                                  float surfaceHeight, ResourceLocation itemId, boolean hasFoil, int dyeColor,
                                  PublicPhase phase, int revision, int lifetimeTicks) {

    public enum PublicPhase {
        OPEN,
        READING,
        BINDING;

        public static PublicPhase byOrdinal(int ord) {
            PublicPhase[] vals = values();
            return ord >= 0 && ord < vals.length ? vals[ord] : OPEN;
        }
    }

    public static final ResourceLocation EMPTY_ITEM = new ResourceLocation("minecraft", "air");

    public ItemStack reconstructSafeStack() {
        if (EMPTY_ITEM.equals(itemId)) return ItemStack.EMPTY;
        Item item = BuiltInRegistries.ITEM.get(itemId);
        if (item == Items.AIR) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(item);
        if (dyeColor >= 0 && stack.getItem() instanceof net.minecraft.world.item.DyeableLeatherItem dyeable) {
            dyeable.setColor(stack, dyeColor);
        }
        return stack;
    }

    public static void encode(TableDisplaySyncS2C msg, FriendlyByteBuf buf) {
        buf.writeUUID(msg.displayId);
        buf.writeResourceLocation(msg.dimension);
        buf.writeBlockPos(msg.pos);
        buf.writeByte(TableFrame.normalizeHorizontal(msg.facing).get2DDataValue());
        buf.writeFloat(Float.isFinite(msg.surfaceHeight) ? msg.surfaceHeight : (float) TableFrame.DEFAULT_SURFACE_HEIGHT);
        buf.writeResourceLocation(msg.itemId == null ? EMPTY_ITEM : msg.itemId);
        buf.writeBoolean(msg.hasFoil);
        buf.writeInt(msg.dyeColor);
        buf.writeByte(msg.phase.ordinal());
        buf.writeVarInt(Math.max(0, msg.revision));
        buf.writeVarInt(Math.max(1, Math.min(2400, msg.lifetimeTicks)));
    }

    public static TableDisplaySyncS2C decode(FriendlyByteBuf buf) {
        UUID displayId = buf.readUUID();
        ResourceLocation dim = buf.readResourceLocation();
        BlockPos pos = buf.readBlockPos();
        Direction facing = Direction.from2DDataValue(buf.readUnsignedByte() & 3);
        float rawH = buf.readFloat();
        float surfaceH = Float.isFinite(rawH) ? Math.max(0.25F, Math.min(1.5F, rawH)) : (float) TableFrame.DEFAULT_SURFACE_HEIGHT;
        ResourceLocation itemId = buf.readResourceLocation();
        boolean hasFoil = buf.readBoolean();
        int dyeColor = buf.readInt();
        PublicPhase phase = PublicPhase.byOrdinal(buf.readUnsignedByte());
        int revision = Math.max(0, buf.readVarInt());
        int lifetime = Math.max(1, Math.min(2400, buf.readVarInt()));
        return new TableDisplaySyncS2C(displayId, dim, pos, facing, surfaceH, itemId, hasFoil, dyeColor, phase, revision, lifetime);
    }

    public static void handle(TableDisplaySyncS2C msg, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.onTableDisplaySync(msg));
    }
}
