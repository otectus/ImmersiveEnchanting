package com.otectus.immersiveenchantment.network;

import com.otectus.immersiveenchanting.api.TablePresentationCapability;
import com.otectus.immersiveenchantment.client.ClientPacketHandler;
import com.otectus.immersiveenchantment.config.ServerConfig;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Private projection of the three grimoire offers for the owning player only. Contains only allowed clues, costs,
 * availability, action kind, permitted difficulty tier and denial reasons; never hidden secondary enchantments,
 * seeds or full plans.
 */
public record TablePageUpdateS2C(UUID openToken, int containerId, int revision, List<OfferEntry> offers,
                                 Component fuelName, int fuelCount, boolean targetPresent,
                                 @Nullable Component targetExplanation,
                                 ServerConfig.FailureCostMode failureCostMode, boolean advanceSeedOnFailure,
                                 List<TablePresentationCapability.TableAction> extraActions,
                                 @Nullable TablePresentationCapability.TableStats stats) {

    private static final int MAX_OFFERS = 4;
    private static final int MAX_ACTIONS = 8;

    /** What pressing the embossed seal would do for this offer. */
    public enum ActionKind {
        EMPTY,
        UNFUNDED,
        LOCKED,
        DIRECT_BYPASS,
        BIND_RITUAL;

        public static ActionKind byOrdinal(int ord) {
            ActionKind[] vals = values();
            return ord >= 0 && ord < vals.length ? vals[ord] : EMPTY;
        }
    }

    public record OfferEntry(int index, ActionKind action, int displayedRequirement, int xpLevelsCost, int xpPointsCost,
                             int fuelCost, @Nullable ResourceLocation clueId, int clueLevel, boolean clueKnown,
                             byte tier, @Nullable Component denial, @Nullable Component missingReason,
                             boolean transformation) {}

    public static void encode(TablePageUpdateS2C msg, FriendlyByteBuf buf) {
        buf.writeUUID(msg.openToken);
        buf.writeVarInt(msg.containerId);
        buf.writeVarInt(Math.max(0, msg.revision));
        int offerCount = Math.min(MAX_OFFERS, msg.offers.size());
        buf.writeVarInt(offerCount);
        for (int i = 0; i < offerCount; i++) {
            OfferEntry e = msg.offers.get(i);
            buf.writeVarInt(e.index);
            buf.writeByte(e.action.ordinal());
            buf.writeVarInt(e.displayedRequirement);
            buf.writeVarInt(e.xpLevelsCost);
            buf.writeVarInt(e.xpPointsCost);
            buf.writeVarInt(e.fuelCost);
            buf.writeBoolean(e.clueId != null);
            if (e.clueId != null) buf.writeResourceLocation(e.clueId);
            buf.writeVarInt(e.clueLevel);
            buf.writeBoolean(e.clueKnown);
            buf.writeByte(e.tier);
            buf.writeBoolean(e.denial != null);
            if (e.denial != null) buf.writeComponent(e.denial);
            buf.writeBoolean(e.missingReason != null);
            if (e.missingReason != null) buf.writeComponent(e.missingReason);
            buf.writeBoolean(e.transformation);
        }
        buf.writeComponent(msg.fuelName);
        buf.writeVarInt(Math.max(0, msg.fuelCount));
        buf.writeBoolean(msg.targetPresent);
        buf.writeBoolean(msg.targetExplanation != null);
        if (msg.targetExplanation != null) buf.writeComponent(msg.targetExplanation);
        buf.writeByte(msg.failureCostMode.ordinal());
        buf.writeBoolean(msg.advanceSeedOnFailure);
        int actionCount = Math.min(MAX_ACTIONS, msg.extraActions.size());
        buf.writeVarInt(actionCount);
        for (int i = 0; i < actionCount; i++) {
            TablePresentationCapability.TableAction a = msg.extraActions.get(i);
            buf.writeVarInt(a.buttonId());
            buf.writeComponent(a.label());
            buf.writeComponent(a.costHint());
            buf.writeBoolean(a.enabled());
        }
        buf.writeBoolean(msg.stats != null);
        if (msg.stats != null) {
            buf.writeFloat(msg.stats.eterna());
            buf.writeFloat(msg.stats.quanta());
            buf.writeFloat(msg.stats.arcana());
            buf.writeFloat(msg.stats.rectification());
            buf.writeVarInt(msg.stats.clues());
            buf.writeBoolean(msg.stats.treasure());
        }
    }

    public static TablePageUpdateS2C decode(FriendlyByteBuf buf) {
        UUID token = buf.readUUID();
        int containerId = buf.readVarInt();
        int revision = Math.max(0, buf.readVarInt());
        int offerCount = buf.readVarInt();
        if (offerCount < 0 || offerCount > MAX_OFFERS) throw new DecoderException("invalid offer count: " + offerCount);
        List<OfferEntry> offers = new ArrayList<>(offerCount);
        for (int i = 0; i < offerCount; i++) {
            int idx = buf.readVarInt();
            ActionKind action = ActionKind.byOrdinal(buf.readUnsignedByte());
            int req = buf.readVarInt();
            int xpLv = buf.readVarInt();
            int xpPts = buf.readVarInt();
            int fuel = buf.readVarInt();
            ResourceLocation clueId = buf.readBoolean() ? buf.readResourceLocation() : null;
            int clueLv = buf.readVarInt();
            boolean clueKnown = buf.readBoolean();
            byte tier = buf.readByte();
            Component denial = buf.readBoolean() ? buf.readComponent() : null;
            Component missing = buf.readBoolean() ? buf.readComponent() : null;
            boolean transform = buf.readBoolean();
            offers.add(new OfferEntry(idx, action, req, xpLv, xpPts, fuel, clueId, clueLv, clueKnown, tier, denial, missing, transform));
        }
        Component fuelName = buf.readComponent();
        int fuelCount = Math.max(0, buf.readVarInt());
        boolean targetPresent = buf.readBoolean();
        Component targetExp = buf.readBoolean() ? buf.readComponent() : null;
        int failOrd = buf.readUnsignedByte();
        ServerConfig.FailureCostMode[] modes = ServerConfig.FailureCostMode.values();
        ServerConfig.FailureCostMode failMode = failOrd < modes.length ? modes[failOrd] : ServerConfig.FailureCostMode.FULL;
        boolean advanceSeed = buf.readBoolean();
        int actionCount = buf.readVarInt();
        if (actionCount < 0 || actionCount > MAX_ACTIONS) throw new DecoderException("invalid action count: " + actionCount);
        List<TablePresentationCapability.TableAction> actions = new ArrayList<>(actionCount);
        for (int i = 0; i < actionCount; i++) {
            actions.add(new TablePresentationCapability.TableAction(buf.readVarInt(), buf.readComponent(), buf.readComponent(), buf.readBoolean()));
        }
        TablePresentationCapability.TableStats stats = null;
        if (buf.readBoolean()) {
            stats = new TablePresentationCapability.TableStats(buf.readFloat(), buf.readFloat(), buf.readFloat(),
                    buf.readFloat(), buf.readVarInt(), buf.readBoolean());
        }
        return new TablePageUpdateS2C(token, containerId, revision, List.copyOf(offers), fuelName, fuelCount,
                targetPresent, targetExp, failMode, advanceSeed, List.copyOf(actions), stats);
    }

    public static void handle(TablePageUpdateS2C msg, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.onTablePageUpdate(msg));
    }
}
