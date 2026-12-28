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
import org.jetbrains.annotations.Nullable;

/**
 * Ritual complexity tier (0-5, or -1 for no offer) of each of the three offers, and, since 1.1.0, the reason a
 * {@code RitualPlanEvent} listener locked an offer (null when it is open). Difficulty and locks only, never identities.
 */
public record OfferDifficultyS2C(int containerId, byte[] tiers, @Nullable Component[] denials)
        implements CustomPacketPayload {

    public static final Type<OfferDifficultyS2C> TYPE = new Type<>(ImmersiveEnchantment.id("offer_difficulty"));

    public static final StreamCodec<RegistryFriendlyByteBuf, OfferDifficultyS2C> STREAM_CODEC =
            StreamCodec.of((buf, msg) -> encode(msg, buf), OfferDifficultyS2C::decode);

    public OfferDifficultyS2C(int containerId, byte[] tiers) {
        this(containerId, tiers, new Component[tiers.length]);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(OfferDifficultyS2C msg, RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(msg.containerId);
        buf.writeByteArray(msg.tiers);
        Component[] denials = msg.denials == null ? new Component[msg.tiers.length] : msg.denials;
        buf.writeVarInt(denials.length);
        for (Component denial : denials) {
            buf.writeBoolean(denial != null);
            if (denial != null) ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, denial);
        }
    }

    public static OfferDifficultyS2C decode(RegistryFriendlyByteBuf buf) {
        int containerId = buf.readVarInt();
        byte[] tiers = buf.readByteArray(8);
        int count = Math.min(8, buf.readVarInt());
        Component[] denials = new Component[count];
        for (int i = 0; i < count; i++) {
            denials[i] = buf.readBoolean() ? ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf) : null;
        }
        return new OfferDifficultyS2C(containerId, tiers, denials);
    }

    public static void handle(OfferDifficultyS2C msg, IPayloadContext ctx) {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            ctx.enqueueWork(() -> ClientPacketHandler.onOfferDifficulty(msg));
        }
    }
}
