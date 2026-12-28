package com.otectus.immersiveenchantment.network;

import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import com.otectus.immersiveenchantment.client.ClientPacketHandler;
import com.otectus.immersiveenchantment.ritual.RitualParams;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Everything the client needs to play the ritual, and nothing about the hidden plan: the pattern seed and resolved
 * parameters (the client generates the same timeline), the theme, the echoed request correlation id, and the offer's
 * clue, which the table already showed. The client's ritual clock starts when this arrives.
 */
public record RitualStartedS2C(UUID sessionId, int containerId, int offerIndex, long patternSeed, String patternSetId,
                               int generatorVersion, RitualParams params, ResourceLocation theme,
                               @Nullable ResourceLocation clueId, int clueLevel, int requestId)
        implements CustomPacketPayload {

    public static final Type<RitualStartedS2C> TYPE = new Type<>(ImmersiveEnchantment.id("ritual_started"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RitualStartedS2C> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), RitualStartedS2C::decode);

    public RitualStartedS2C(UUID sessionId, int containerId, int offerIndex, long patternSeed, String patternSetId,
                            int generatorVersion, RitualParams params, ResourceLocation theme,
                            @Nullable ResourceLocation clueId, int clueLevel) {
        this(sessionId, containerId, offerIndex, patternSeed, patternSetId, generatorVersion, params, theme, clueId, clueLevel, 0);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(RitualStartedS2C msg, FriendlyByteBuf buf) {
        buf.writeUUID(msg.sessionId);
        buf.writeVarInt(msg.containerId);
        buf.writeVarInt(msg.offerIndex);
        buf.writeLong(msg.patternSeed);
        buf.writeUtf(msg.patternSetId, 256);
        buf.writeVarInt(msg.generatorVersion);
        ParamsCodec.write(buf, msg.params);
        buf.writeResourceLocation(msg.theme);
        buf.writeBoolean(msg.clueId != null);
        if (msg.clueId != null) buf.writeResourceLocation(msg.clueId);
        buf.writeVarInt(msg.clueLevel);
        buf.writeVarInt(msg.requestId);
    }

    public static RitualStartedS2C decode(FriendlyByteBuf buf) {
        UUID id = buf.readUUID();
        int container = buf.readVarInt();
        int offer = buf.readVarInt();
        long seed = buf.readLong();
        String set = buf.readUtf(256);
        int version = buf.readVarInt();
        RitualParams params = ParamsCodec.read(buf);
        ResourceLocation theme = buf.readResourceLocation();
        ResourceLocation clue = buf.readBoolean() ? buf.readResourceLocation() : null;
        int clueLevel = buf.readVarInt();
        int requestId = buf.readVarInt();
        return new RitualStartedS2C(id, container, offer, seed, set, version, params, theme, clue, clueLevel, requestId);
    }

    public static void handle(RitualStartedS2C msg, IPayloadContext ctx) {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            ctx.enqueueWork(() -> ClientPacketHandler.onStarted(msg));
        }
    }
}
