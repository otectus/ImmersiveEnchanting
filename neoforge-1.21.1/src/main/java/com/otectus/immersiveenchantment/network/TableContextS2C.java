package com.otectus.immersiveenchantment.network;

import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import com.otectus.immersiveenchantment.client.ClientPacketHandler;
import com.otectus.immersiveenchantment.table.TableFrame;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/**
 * Authoritative binding between a player's open enchanting menu and its physical table block.
 * Sent when an eligible table opens (or expires with {@code active = false}).
 */
public record TableContextS2C(UUID openToken, int containerId, boolean active, ResourceLocation dimension,
                              BlockPos pos, Direction approachSide, float surfaceHeight, int targetSlot,
                              int fuelSlot, boolean persistentInventory, ResourceLocation adapterId, int revision)
        implements CustomPacketPayload {

    public static final Type<TableContextS2C> TYPE = new Type<>(ImmersiveEnchantment.id("table_context"));

    public static final StreamCodec<RegistryFriendlyByteBuf, TableContextS2C> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), TableContextS2C::decode);

    public static TableContextS2C expired(UUID openToken, int containerId) {
        return new TableContextS2C(openToken, containerId, false, ResourceLocation.withDefaultNamespace("overworld"),
                BlockPos.ZERO, Direction.SOUTH, (float) TableFrame.DEFAULT_SURFACE_HEIGHT, 0, 1, false,
                ImmersiveEnchantment.id("vanilla"), 0);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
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

    public static void handle(TableContextS2C msg, IPayloadContext ctx) {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            ctx.enqueueWork(() -> ClientPacketHandler.onTableContext(msg));
        }
    }
}
