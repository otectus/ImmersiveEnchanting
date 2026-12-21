package com.otectus.immersiveenchantment.network;

import com.otectus.immersiveenchantment.client.ClientPacketHandler;
import com.otectus.immersiveenchantment.table.TableFrame;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Authoritative binding between a player's open enchanting menu and its physical table block.
 * Sent when an eligible table opens (or expires with {@code active = false}).
 */
public record TableContextS2C(UUID openToken, int containerId, boolean active, ResourceLocation dimension,
                              BlockPos pos, Direction approachSide, float surfaceHeight, int targetSlot,
                              int fuelSlot, boolean persistentInventory, ResourceLocation adapterId, int revision) {

    public static TableContextS2C expired(UUID openToken, int containerId) {
        return new TableContextS2C(openToken, containerId, false, new ResourceLocation("minecraft", "overworld"),
                BlockPos.ZERO, Direction.SOUTH, (float) TableFrame.DEFAULT_SURFACE_HEIGHT, 0, 1, false,
                new ResourceLocation("immersive_enchanting", "vanilla"), 0);
    }

    public static void encode(TableContextS2C msg, FriendlyByteBuf buf) {
        buf.writeUUID(msg.openToken);
        buf.writeVarInt(msg.containerId);
        buf.writeBoolean(msg.active);
        buf.writeResourceLocation(msg.dimension);
        buf.writeBlockPos(msg.pos);
        buf.writeByte(TableFrame.normalizeHorizontal(msg.approachSide).get2DDataValue());
        buf.writeFloat(Float.isFinite(msg.surfaceHeight) ? msg.surfaceHeight : (float) TableFrame.DEFAULT_SURFACE_HEIGHT);
        buf.writeVarInt(msg.targetSlot);
        buf.writeVarInt(msg.fuelSlot);
        buf.writeBoolean(msg.persistentInventory);
        buf.writeResourceLocation(msg.adapterId);
        buf.writeVarInt(Math.max(0, msg.revision));
    }

    public static TableContextS2C decode(FriendlyByteBuf buf) {
        UUID token = buf.readUUID();
        int containerId = buf.readVarInt();
        boolean active = buf.readBoolean();
        ResourceLocation dim = buf.readResourceLocation();
        BlockPos pos = buf.readBlockPos();
        Direction approach = Direction.from2DDataValue(buf.readUnsignedByte() & 3);
        float rawHeight = buf.readFloat();
        float height = Float.isFinite(rawHeight) ? Math.max(0.25F, Math.min(1.5F, rawHeight)) : (float) TableFrame.DEFAULT_SURFACE_HEIGHT;
        int targetSlot = Math.max(0, buf.readVarInt());
        int fuelSlot = Math.max(0, buf.readVarInt());
        boolean persistent = buf.readBoolean();
        ResourceLocation adapterId = buf.readResourceLocation();
        int revision = Math.max(0, buf.readVarInt());
        return new TableContextS2C(token, containerId, active, dim, pos, approach, height, targetSlot, fuelSlot,
                persistent, adapterId, revision);
    }

    public static void handle(TableContextS2C msg, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.onTableContext(msg));
    }
}
