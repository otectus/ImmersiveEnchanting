package com.otectus.immersiveenchantment.network;

import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import com.otectus.immersiveenchantment.session.RitualSessionManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * The player committed an enchant offer (via the living grimoire seal or the compatible screen).
 * Only the container, offer, request correlation, optional world-table context and timing-assist preference are sent;
 * the server validates everything else.
 */
public record StartRitualC2S(int containerId, int offerIndex, float timingAssist, int requestId,
                             @Nullable UUID openToken, int revision) implements CustomPacketPayload {

    public static final Type<StartRitualC2S> TYPE = new Type<>(ImmersiveEnchantment.id("start_ritual"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StartRitualC2S> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), StartRitualC2S::decode);

    public StartRitualC2S(int containerId, int offerIndex, float timingAssist) {
        this(containerId, offerIndex, timingAssist, 0, null, -1);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(StartRitualC2S msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.containerId);
        buf.writeVarInt(msg.offerIndex);
        buf.writeFloat(Float.isFinite(msg.timingAssist) ? msg.timingAssist : 1.0F);
        buf.writeVarInt(msg.requestId);
        buf.writeBoolean(msg.openToken != null);
        if (msg.openToken != null) {
            buf.writeUUID(msg.openToken);
            buf.writeVarInt(msg.revision);
        }
    }

    public static StartRitualC2S decode(FriendlyByteBuf buf) {
        int containerId = buf.readVarInt();
        int offerIndex = buf.readVarInt();
        float rawAssist = buf.readFloat();
        float assist = Float.isFinite(rawAssist) ? rawAssist : 1.0F;
        int requestId = buf.readVarInt();
        UUID token = null;
        int revision = -1;
        if (buf.readBoolean()) {
            token = buf.readUUID();
            revision = buf.readVarInt();
        }
        return new StartRitualC2S(containerId, offerIndex, assist, requestId, token, revision);
    }

    public static void handle(StartRitualC2S msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player) {
                RitualSessionManager.start(player, msg.containerId, msg.offerIndex, msg.timingAssist,
                        msg.requestId, msg.openToken, msg.revision);
            }
        });
    }
}
