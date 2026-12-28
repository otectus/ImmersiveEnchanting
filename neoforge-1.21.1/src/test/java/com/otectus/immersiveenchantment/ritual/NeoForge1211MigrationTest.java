package com.otectus.immersiveenchantment.ritual;

import com.otectus.immersiveenchanting.api.AbortReason;
import com.otectus.immersiveenchanting.api.TablePresentationCapability;
import com.otectus.immersiveenchanting.ritual.OutcomeBand;
import com.otectus.immersiveenchantment.config.ServerConfig;
import com.otectus.immersiveenchantment.enchanting.EnchantmentSupport;
import com.otectus.immersiveenchantment.network.OfferDifficultyS2C;
import com.otectus.immersiveenchantment.network.ParamsCodec;
import com.otectus.immersiveenchantment.network.RitualAbortedS2C;
import com.otectus.immersiveenchantment.network.RitualCancelC2S;
import com.otectus.immersiveenchantment.network.RitualInputBatchC2S;
import com.otectus.immersiveenchantment.network.RitualResolvedS2C;
import com.otectus.immersiveenchantment.network.RitualStartedS2C;
import com.otectus.immersiveenchantment.network.StartRitualC2S;
import com.otectus.immersiveenchantment.network.TableContextS2C;
import com.otectus.immersiveenchantment.network.TableDisplayFinishS2C;
import com.otectus.immersiveenchantment.network.TableDisplaySyncS2C;
import com.otectus.immersiveenchantment.network.TablePageUpdateS2C;
import com.otectus.immersiveenchantment.network.TableTransferC2S;
import com.otectus.immersiveenchantment.network.TableTransferResultS2C;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression tests for the Minecraft 1.21.1 / NeoForge 21.1.x migration:
 * weight-to-rarity compatibility mapping, StreamCodec packet round-trips, and malformed-payload guards.
 */
class NeoForge1211MigrationTest {
    private static RegistryFriendlyByteBuf newBuf() {
        return new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
    }

    @Test
    void weightToRarityPreservesVanilla1201MappingAndCustomDatapackWeights() {
        // Exact vanilla 1.20.1 weights: COMMON=10, UNCOMMON=5, RARE=2, VERY_RARE=1
        assertEquals(EnchantmentSupport.Rarity.COMMON, EnchantmentSupport.Rarity.fromWeight(10));
        assertEquals(EnchantmentSupport.Rarity.UNCOMMON, EnchantmentSupport.Rarity.fromWeight(5));
        assertEquals(EnchantmentSupport.Rarity.RARE, EnchantmentSupport.Rarity.fromWeight(2));
        assertEquals(EnchantmentSupport.Rarity.VERY_RARE, EnchantmentSupport.Rarity.fromWeight(1));

        // Custom datapack weights interpolate monotonically without crashing or dropping enchantments.
        assertEquals(EnchantmentSupport.Rarity.COMMON, EnchantmentSupport.Rarity.fromWeight(15));
        assertEquals(EnchantmentSupport.Rarity.UNCOMMON, EnchantmentSupport.Rarity.fromWeight(9));
        assertEquals(EnchantmentSupport.Rarity.UNCOMMON, EnchantmentSupport.Rarity.fromWeight(6));
        assertEquals(EnchantmentSupport.Rarity.RARE, EnchantmentSupport.Rarity.fromWeight(4));
        assertEquals(EnchantmentSupport.Rarity.RARE, EnchantmentSupport.Rarity.fromWeight(3));
        assertEquals(EnchantmentSupport.Rarity.VERY_RARE, EnchantmentSupport.Rarity.fromWeight(0));
        assertEquals(EnchantmentSupport.Rarity.VERY_RARE, EnchantmentSupport.Rarity.fromWeight(-5));

        // Ensure rarity ranks match Forge 1.20.1 DifficultyCalculator constants (0..3).
        assertEquals(0, EnchantmentSupport.Rarity.COMMON.rank());
        assertEquals(1, EnchantmentSupport.Rarity.UNCOMMON.rank());
        assertEquals(2, EnchantmentSupport.Rarity.RARE.rank());
        assertEquals(3, EnchantmentSupport.Rarity.VERY_RARE.rank());
    }

    @Test
    void paramsAndAllPacketsRoundTripCleanlyOverStreamCodecs() {
        RitualParams params = ParamsResolver.resolve(PatternSetDef.DEFAULT, 52.0,
                ParamsResolver.Tuning.DEFAULT, ParamsResolver.Shaping.NONE);
        ResourceLocation theme = ResourceLocation.fromNamespaceAndPath("immersive_enchanting", "arcane");
        ResourceLocation dim = ResourceLocation.fromNamespaceAndPath("minecraft", "overworld");
        ResourceLocation swordId = ResourceLocation.fromNamespaceAndPath("minecraft", "diamond_sword");
        ResourceLocation sharpId = ResourceLocation.fromNamespaceAndPath("minecraft", "sharpness");
        UUID sessionId = UUID.randomUUID();
        UUID openToken = UUID.randomUUID();
        BlockPos pos = new BlockPos(10, 64, -22);

        // ParamsCodec round-trip
        RegistryFriendlyByteBuf buf = newBuf();
        ParamsCodec.write(buf, params);
        assertEquals(params, ParamsCodec.read(buf));

        // C2S packets
        buf = newBuf();
        var startReq = new StartRitualC2S(7, 2, 1.0F, 12, openToken, 4);
        StartRitualC2S.STREAM_CODEC.encode(buf, startReq);
        assertEquals(startReq, StartRitualC2S.STREAM_CODEC.decode(buf));

        buf = newBuf();
        var inputBatch = new RitualInputBatchC2S(sessionId, 3, true, List.of(
                new InputRecord(1500, 0, true), new InputRecord(1545, 0, false)));
        RitualInputBatchC2S.STREAM_CODEC.encode(buf, inputBatch);
        assertEquals(inputBatch, RitualInputBatchC2S.STREAM_CODEC.decode(buf));

        buf = newBuf();
        var cancel = new RitualCancelC2S(sessionId);
        RitualCancelC2S.STREAM_CODEC.encode(buf, cancel);
        assertEquals(cancel, RitualCancelC2S.STREAM_CODEC.decode(buf));

        buf = newBuf();
        var transfer = TableTransferC2S.slotOp(openToken, 5, 9, TableTransferC2S.Verb.SEAT_FUEL_TO_THREE, 1);
        TableTransferC2S.STREAM_CODEC.encode(buf, transfer);
        assertEquals(transfer, TableTransferC2S.STREAM_CODEC.decode(buf));

        // S2C packets
        buf = newBuf();
        var started = new RitualStartedS2C(sessionId, 7, 2, 987654321L, "immersive_enchanting:default",
                PatternGenerator.VERSION, params, theme, sharpId, 4, 12);
        RitualStartedS2C.STREAM_CODEC.encode(buf, started);
        assertEquals(started, RitualStartedS2C.STREAM_CODEC.decode(buf));

        buf = newBuf();
        var resolved = new RitualResolvedS2C(sessionId, OutcomeBand.STABLE, 91.5, 93.0, 8, 2, 1, 0, 11, false,
                List.of(new RitualResolvedS2C.Entry(sharpId, 4, 0)),
                List.of(new RitualResolvedS2C.Entry(sharpId, 4, 0)),
                3, 0, 3, true);
        RitualResolvedS2C.STREAM_CODEC.encode(buf, resolved);
        assertEquals(resolved, RitualResolvedS2C.STREAM_CODEC.decode(buf));

        buf = newBuf();
        var aborted = new RitualAbortedS2C(sessionId, 7, AbortReason.DENIED_BY_MOD, Component.literal("Locked"), 12);
        RitualAbortedS2C.STREAM_CODEC.encode(buf, aborted);
        var decodedAborted = RitualAbortedS2C.STREAM_CODEC.decode(buf);
        assertEquals(aborted.sessionId(), decodedAborted.sessionId());
        assertEquals(aborted.reason(), decodedAborted.reason());
        assertEquals("Locked", decodedAborted.detail().getString());

        buf = newBuf();
        var abortedNull = new RitualAbortedS2C(null, 7, AbortReason.CANCELLED, null, 0);
        RitualAbortedS2C.STREAM_CODEC.encode(buf, abortedNull);
        assertNull(RitualAbortedS2C.STREAM_CODEC.decode(buf).detail());

        buf = newBuf();
        var diff = new OfferDifficultyS2C(7, new byte[]{0, 2, 4}, new Component[]{null, Component.literal("No"), null});
        OfferDifficultyS2C.STREAM_CODEC.encode(buf, diff);
        var decodedDiff = OfferDifficultyS2C.STREAM_CODEC.decode(buf);
        assertEquals(7, decodedDiff.containerId());
        assertArrayEquals(diff.tiers(), decodedDiff.tiers());
        assertNull(decodedDiff.denials()[0]);
        assertEquals("No", decodedDiff.denials()[1].getString());

        buf = newBuf();
        var ctx = new TableContextS2C(openToken, 7, true, dim, pos, Direction.NORTH, 0.75F, 0, 1, false,
                ResourceLocation.fromNamespaceAndPath("immersive_enchanting", "vanilla"), 2);
        TableContextS2C.STREAM_CODEC.encode(buf, ctx);
        assertEquals(ctx, TableContextS2C.STREAM_CODEC.decode(buf));

        buf = newBuf();
        var page = new TablePageUpdateS2C(openToken, 7, 3,
                List.of(new TablePageUpdateS2C.OfferEntry(0, TablePageUpdateS2C.ActionKind.BIND_RITUAL, 30, 3, 0, 3,
                        sharpId, 4, true, (byte) 3, null, null, false)),
                Component.literal("Lapis Lazuli"), 12, true, null,
                ServerConfig.FailureCostMode.FULL, true,
                List.of(new TablePresentationCapability.TableAction(4, Component.literal("Reroll"), Component.literal("Cost 1"), true)),
                new TablePresentationCapability.TableStats(30F, 15F, 20F, 100F, 2, true));
        TablePageUpdateS2C.STREAM_CODEC.encode(buf, page);
        var decodedPage = TablePageUpdateS2C.STREAM_CODEC.decode(buf);
        assertEquals(page.openToken(), decodedPage.openToken());
        assertEquals(1, decodedPage.offers().size());
        assertEquals(page.stats(), decodedPage.stats());
        assertEquals("Reroll", decodedPage.extraActions().get(0).label().getString());

        buf = newBuf();
        var transferRes = new TableTransferResultS2C(openToken, 9, true, null, 6);
        TableTransferResultS2C.STREAM_CODEC.encode(buf, transferRes);
        assertEquals(transferRes, TableTransferResultS2C.STREAM_CODEC.decode(buf));

        buf = newBuf();
        var displaySync = new TableDisplaySyncS2C(openToken, dim, pos, Direction.SOUTH, 0.75F,
                swordId, true, 0x3C44AA, TableDisplaySyncS2C.PublicPhase.BINDING, 4, 600);
        TableDisplaySyncS2C.STREAM_CODEC.encode(buf, displaySync);
        assertEquals(displaySync, TableDisplaySyncS2C.STREAM_CODEC.decode(buf));

        buf = newBuf();
        var displayFinish = new TableDisplayFinishS2C(openToken, dim, pos, 5,
                TableDisplayFinishS2C.Kind.APPLIED, swordId, true, -1);
        TableDisplayFinishS2C.STREAM_CODEC.encode(buf, displayFinish);
        assertEquals(displayFinish, TableDisplayFinishS2C.STREAM_CODEC.decode(buf));
    }

    @Test
    void oversizedInputBatchIsFlaggedMalformedAndRejectedSafely() {
        List<InputRecord> huge = new ArrayList<>(400);
        for (int i = 0; i < 400; i++) huge.add(new InputRecord(i * 10, i & 3, (i & 1) == 0));
        RegistryFriendlyByteBuf buf = newBuf();
        buf.writeUUID(UUID.randomUUID());
        buf.writeVarInt(0);
        buf.writeBoolean(false);
        buf.writeVarInt(huge.size());
        for (InputRecord r : huge) {
            buf.writeVarInt(r.timeMs());
            buf.writeByte(r.lane());
            buf.writeBoolean(r.pressed());
        }
        RitualInputBatchC2S decoded = RitualInputBatchC2S.STREAM_CODEC.decode(buf);
        assertTrue(decoded.malformed(), "oversized input batch must be marked malformed");
        assertFalse(decoded.complete());
    }
}
