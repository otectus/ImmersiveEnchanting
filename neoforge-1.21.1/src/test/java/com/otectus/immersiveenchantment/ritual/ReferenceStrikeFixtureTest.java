package com.otectus.immersiveenchantment.ritual;

import com.otectus.immersiveenchanting.ritual.OutcomeBand;

import com.otectus.immersiveenchantment.client.ClientRitual;
import com.otectus.immersiveenchantment.client.ClientRitual.ReactionEvent;
import com.otectus.immersiveenchantment.client.ClientRitual.ReactionKind;
import com.otectus.immersiveenchantment.client.render.table.ItemReactionRenderer;
import com.otectus.immersiveenchantment.client.render.table.ItemReactionRenderer.ReactionState;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Reproduces the Section 11 reference fixtures (five-note strike sequence, single-event chords, single-event holds,
 * stray press, frame-skip miss preservation, item-reaction luminance separation, and 600-pattern baseline).
 */
class ReferenceStrikeFixtureTest {
    private static final int[] SAFE_LANES = {0x56B4E9, 0xE69F00, 0x2FBF8F, 0xCC79A7};

    private static RitualParams expertParams() {
        // 4 lanes, 120 BPM, 3 count-in beats, Expert windows 70 / 110 / 155 ms.
        return new RitualParams(PatternGenerator.VERSION, 3, 55.0, 4, 5, 120.0,
                70, 110, 155, true, true, 2, 1, 96, 25_000, 3, 0.0, 0.0, PatternSetDef.defaultMotifs());
    }

    private static RitualPattern fiveTapPattern() {
        List<RitualEvent> events = List.of(
                RitualEvent.tap(0, 0, 1500),
                RitualEvent.tap(1, 0, 2000),
                RitualEvent.tap(2, 0, 2500),
                RitualEvent.tap(3, 0, 3000),
                RitualEvent.tap(4, 0, 3500));
        return new RitualPattern(PatternGenerator.VERSION, events, 1500, 3500, 250.0, 4);
    }

    private static List<InputRecord> fiveTapInputs() {
        return List.of(
                new InputRecord(1500, 0, true), new InputRecord(1540, 0, false),
                new InputRecord(2090, 0, true), new InputRecord(2130, 0, false),
                new InputRecord(2640, 0, true), new InputRecord(2680, 0, false),
                // 3000 is missed completely
                new InputRecord(3500, 0, true), new InputRecord(3540, 0, false));
    }

    @Test
    void fixedTraceSurvivesFrameRatesAndAStall() {
        var pattern = fiveTapPattern();
        var inputs = fiveTapInputs();
        var expected = ScoreEngine.score(pattern, expertParams(), inputs);
        for (int fps : new int[]{30, 60, 144}) {
            var engine = new ScoreEngine(pattern, expertParams());
            int next = 0;
            for (int frame = 0; frame < fps * 4; frame++) {
                int now = frame * 1000 / fps;
                if (now >= 3000 && now < 3250) continue;
                while (next < inputs.size() && inputs.get(next).timeMs() <= now) engine.input(inputs.get(next++));
                engine.advance(now);
            }
            assertEquals(expected, engine.finish());
        }
    }

    @Test
    void fiveTapReferenceFixtureMatchesExactScoreAndReactionOrdering() {
        RitualParams params = expertParams();
        RitualPattern pattern = fiveTapPattern();
        List<InputRecord> inputs = fiveTapInputs();

        // 1. Batch score check.
        ScoreResult batch = ScoreEngine.score(pattern, params, inputs);
        assertEquals(64.25, batch.finalScore(), 1e-6);
        assertEquals(64, (int) Math.floor(batch.finalScore()));
        assertEquals(64.6, batch.accuracy(), 0.05);
        assertEquals(3, batch.longestCombo());
        assertEquals(68.0, batch.stability(), 1e-6);
        assertEquals(OutcomeBand.WEAK, OutcomeRules.DEFAULT.band(batch.finalScore()));

        // 2. Incremental ClientRitual replay with a simulated frame stall jumping directly across 3155 (3140 -> 3210).
        AtomicLong clock = new AtomicLong(0);
        List<InputRecord> sent = new ArrayList<>();
        ClientRitual ritual = new ClientRitual(params, pattern, ResourceLocation.fromNamespaceAndPath("immersive_enchanting", "arcane"),
                null, -1, new ClientRitual.Host() {
            @Override public void sendInputs(int sequence, List<InputRecord> chunk, boolean complete) { sent.addAll(chunk); }
            @Override public void cancel() {}
            @Override public void finished(ClientRitual r, ScoreResult local) {}
        }, clock::get);
        ritual.setAudioEnabled(false);
        ritual.releaseOnFocusLoss = false;

        ReactionState reactionState = new ReactionState();

        // Press 1 (1500): Perfect
        clock.set(1500); ritual.press(0);
        reactionState.consume(ritual);
        var sPerfect = reactionState.sample(-0.6, -0.5, 1500, 1500, 1.0F, false, SAFE_LANES);
        var sPerfectReduced = reactionState.sample(-0.6, -0.5, 1500, 1500, 1.0F, true, SAFE_LANES);
        clock.set(1540); ritual.release(0);

        // Press 2 (2090): Good
        clock.set(2090); ritual.press(0);
        reactionState.consume(ritual);
        var sGood = reactionState.sample(-0.6, -0.5, 2090, 2090, 1.0F, false, SAFE_LANES);
        var sGoodReduced = reactionState.sample(-0.6, -0.5, 2090, 2090, 1.0F, true, SAFE_LANES);
        clock.set(2130); ritual.release(0);

        // Press 3 (2640): Graze
        clock.set(2640); ritual.press(0);
        reactionState.consume(ritual);
        var sGraze = reactionState.sample(-0.6, -0.5, 2640, 2640, 1.0F, false, SAFE_LANES);
        var sGrazeReduced = reactionState.sample(-0.6, -0.5, 2640, 2640, 1.0F, true, SAFE_LANES);
        clock.set(2680); ritual.release(0);

        // Strict brightness ordering: Perfect > Good > Graze > idle (both normal and reduced flash).
        assertTrue(sPerfect.alpha() > sGood.alpha(), "Perfect must be brighter than Good: " + sPerfect.alpha() + " vs " + sGood.alpha());
        assertTrue(sGood.alpha() > sGraze.alpha(), "Good must be brighter than Graze: " + sGood.alpha() + " vs " + sGraze.alpha());
        assertTrue(sGraze.alpha() > 0.1F, "Graze must still visibly tint the item");
        assertTrue(sPerfectReduced.alpha() > sGoodReduced.alpha() && sGoodReduced.alpha() > sGrazeReduced.alpha() && sGrazeReduced.alpha() > 0.05F,
                "Reduced flash must maintain relative brightness separation");
        assertFalse(sPerfect.isMiss() || sGood.isMiss() || sGraze.isMiss());

        // Event 4 (due 3000, graze deadline 3155): NO premature miss at 3000 or 3155!
        clock.set(3000); ritual.update(); reactionState.consume(ritual);
        assertEquals(3, ritual.reactions().size(), "no premature miss at 3000");
        clock.set(3140); ritual.update(); reactionState.consume(ritual);
        assertEquals(3, ritual.reactions().size(), "still eligible before 3155");
        // Simulate render-frame skip straight across 3155 to 3210!
        clock.set(3210); ritual.update();
        List<ReactionEvent> newlyEmitted = reactionState.consume(ritual);
        assertEquals(1, newlyEmitted.size(), "frame skip must emit miss exactly once");
        ReactionEvent missEv = newlyEmitted.get(0);
        assertEquals(ReactionKind.MISS, missEv.kind());
        assertEquals(3, missEv.eventIndex());
        assertEquals(3155L, missEv.occurredAtMs(), "diagnostic occurrence time stays at deadline 3155");
        assertEquals(3210L, missEv.displayStartMs(), "visual onset starts on first visible frame 3210");

        var sMiss = reactionState.sample(0.0, 0.0, 3210, 3210, 1.0F, false, SAFE_LANES);
        assertTrue(sMiss.isMiss() && sMiss.r() > 0.75F && sMiss.g() < 0.35F && sMiss.alpha() > 0.3F,
                "miss must produce deep red pulse on the item");
        // Verify consuming again on next frame does NOT double-emit or re-trigger miss!
        clock.set(3225); ritual.update();
        assertTrue(reactionState.consume(ritual).isEmpty(), "miss must not repeat");

        // After decay (~3420 ms), item returns completely to baseline with no lingering red tint.
        var sAfterDecay = reactionState.sample(0.0, 0.0, 3420, 3420, 1.0F, false, SAFE_LANES);
        assertEquals(0.0F, sAfterDecay.alpha(), 1e-5F, "no lingering red stain after decay");

        // Press 5 (3500): Perfect blue immediately returns!
        clock.set(3500); ritual.press(0);
        reactionState.consume(ritual);
        var sFifth = reactionState.sample(-0.6, -0.5, 3500, 3500, 1.0F, false, SAFE_LANES);
        assertFalse(sFifth.isMiss(), "fifth note must not show red");
        assertTrue(sFifth.b() > sFifth.r() && sFifth.alpha() > 0.7F, "blue lane 0 contact returns immediately");
        clock.set(3540); ritual.release(0);

        clock.set(4100); ritual.update();
        assertTrue(ritual.isFinished());
        assertEquals(batch, ritual.localResult(), "incremental and batch results must be identical");
        assertEquals(batch, ScoreEngine.score(pattern, params, sent), "batched wire log matches exactly");
    }

    @Test
    void singleEventChordFixturesProduceDistinctColorsAndSingleTransitions() {
        RitualParams params = expertParams();
        RitualPattern pattern = new RitualPattern(PatternGenerator.VERSION, List.of(RitualEvent.chord(0, 0, 3, 1500)),
                1500, 1500, 250.0, 4);

        // Case A: lanes 0 and 3 pressed at 1500 and 1540 -> ONE Perfect chord, two distinct colors simultaneously!
        AtomicLong clock = new AtomicLong(0);
        ClientRitual both = new ClientRitual(params, pattern, ResourceLocation.fromNamespaceAndPath("immersive_enchanting", "arcane"),
                null, -1, noopHost(), clock::get);
        both.setAudioEnabled(false); both.releaseOnFocusLoss = false;
        ReactionState rs = new ReactionState();

        clock.set(1500); both.press(0); rs.consume(both);
        assertEquals(1, both.reactions().size());
        assertEquals(ReactionKind.CHORD_PRIME, both.reactions().get(0).kind());

        clock.set(1540); both.press(3); rs.consume(both);
        long finalized = both.reactions().stream().filter(r -> r.kind() == ReactionKind.HIT).count();
        assertEquals(1, finalized, "only one finalized chord HIT event");
        assertEquals(Judgement.PERFECT, both.engine.judgementOf(0));
        var leftSide = rs.sample(-0.75, 0.0, 1545, 1545, 1.0F, false, SAFE_LANES);
        var rightSide = rs.sample(0.75, 0.0, 1545, 1545, 1.0F, false, SAFE_LANES);
        assertTrue(leftSide.b() > leftSide.r(), "left side shows lane 0 sky-blue: " + leftSide);
        assertTrue(rightSide.r() > rightSide.g(), "right side shows lane 3 reddish-purple: " + rightSide);

        // Case B: only lane 0 pressed -> CHORD_PARTIAL, Graze
        clock.set(0);
        ClientRitual partial = new ClientRitual(params, pattern, ResourceLocation.fromNamespaceAndPath("immersive_enchanting", "arcane"),
                null, -1, noopHost(), clock::get);
        partial.setAudioEnabled(false); partial.releaseOnFocusLoss = false;
        clock.set(1500); partial.press(0);
        clock.set(1700); partial.update();
        assertEquals(Judgement.GRAZE, partial.engine.judgementOf(0));
        assertTrue(partial.reactions().stream().anyMatch(r -> r.kind() == ReactionKind.CHORD_PARTIAL && r.acceptedMask() == 1));

        // Case C: neither pressed -> ONE MISS event, ONE red pulse
        clock.set(0);
        ClientRitual missed = new ClientRitual(params, pattern, ResourceLocation.fromNamespaceAndPath("immersive_enchanting", "arcane"),
                null, -1, noopHost(), clock::get);
        missed.setAudioEnabled(false); missed.releaseOnFocusLoss = false;
        clock.set(1700); missed.update();
        assertEquals(1, missed.reactions().size(), "chord miss emits exactly one MISS reaction");
        assertEquals(ReactionKind.MISS, missed.reactions().get(0).kind());
        assertEquals(9, missed.reactions().get(0).laneMask());
    }

    @Test
    void singleEventHoldFixturesAndStrayPressBehaveExactly() {
        RitualParams params = expertParams();
        RitualPattern pattern = new RitualPattern(PatternGenerator.VERSION, List.of(RitualEvent.hold(0, 1, 1500, 2500)),
                1500, 2500, 250.0, 4);

        // Case 1: released at 1800 -> HOLD_START then HOLD_BROKEN(MISS), one red pulse
        AtomicLong clock = new AtomicLong(0);
        ClientRitual earlyBreak = new ClientRitual(params, pattern, ResourceLocation.fromNamespaceAndPath("immersive_enchanting", "arcane"),
                null, -1, noopHost(), clock::get);
        earlyBreak.setAudioEnabled(false); earlyBreak.releaseOnFocusLoss = false;
        ReactionState rs1 = new ReactionState();
        clock.set(1500); earlyBreak.press(1); rs1.consume(earlyBreak);
        clock.set(1800); earlyBreak.release(1); rs1.consume(earlyBreak);
        assertEquals(Judgement.MISS, earlyBreak.engine.judgementOf(0));
        assertEquals(ReactionKind.HOLD_BROKEN, earlyBreak.reactions().get(1).kind());
        assertTrue(rs1.sample(0, 0, 1805, 1805, 1.0F, false, SAFE_LANES).isMiss());

        // Case 2: released at 2100 -> HOLD_BROKEN(GRAZE), partial credit, combo broken, NO red miss pulse
        clock.set(0);
        ClientRitual lateBreak = new ClientRitual(params, pattern, ResourceLocation.fromNamespaceAndPath("immersive_enchanting", "arcane"),
                null, -1, noopHost(), clock::get);
        lateBreak.setAudioEnabled(false); lateBreak.releaseOnFocusLoss = false;
        ReactionState rs2 = new ReactionState();
        clock.set(1500); lateBreak.press(1); rs2.consume(lateBreak);
        clock.set(2100); lateBreak.release(1); rs2.consume(lateBreak);
        assertEquals(Judgement.GRAZE, lateBreak.engine.judgementOf(0));
        assertEquals(0, lateBreak.engine.combo());
        assertFalse(rs2.sample(0, 0, 2105, 2105, 1.0F, false, SAFE_LANES).isMiss());

        // Case 3: released at 2500 or held past end -> HOLD_COMPLETE(PERFECT), no late penalty
        for (int rel : new int[]{2500, 2700}) {
            clock.set(0);
            ClientRitual full = new ClientRitual(params, pattern, ResourceLocation.fromNamespaceAndPath("immersive_enchanting", "arcane"),
                    null, -1, noopHost(), clock::get);
            full.setAudioEnabled(false); full.releaseOnFocusLoss = false;
            clock.set(1500); full.press(1);
            clock.set(rel); full.update(); full.release(1);
            assertEquals(Judgement.PERFECT, full.engine.judgementOf(0));
            assertTrue(full.reactions().stream().anyMatch(r -> r.kind() == ReactionKind.HOLD_COMPLETE));
        }

        // Case 4: stray press emits STRAY with NO full-item red pulse
        clock.set(0);
        ClientRitual strayTest = new ClientRitual(params, pattern, ResourceLocation.fromNamespaceAndPath("immersive_enchanting", "arcane"),
                null, -1, noopHost(), clock::get);
        strayTest.setAudioEnabled(false); strayTest.releaseOnFocusLoss = false;
        ReactionState rsStray = new ReactionState();
        clock.set(1200); strayTest.press(2); rsStray.consume(strayTest);
        assertEquals(ReactionKind.STRAY, strayTest.reactions().get(0).kind());
        assertEquals(0.0F, rsStray.sample(0, 0, 1205, 1205, 1.0F, false, SAFE_LANES).alpha(), 1e-5F,
                "stray press must never trigger a full-item failure pulse");
    }

    @Test
    void baselineSixHundredPatternsAcrossAllTiersValidateAndScorePerfect() {
        int[] expectedAnchors = {3, 3, 4, 4, 4, 4};
        for (int tier = 0; tier < 6; tier++) {
            DifficultyTier dt = DifficultyTier.byIndex(tier);
            double mid = (dt.lowScore() + dt.highScore()) / 2.0;
            RitualParams p = ParamsResolver.resolve(PatternSetDef.DEFAULT, mid, ParamsResolver.Tuning.DEFAULT, ParamsResolver.Shaping.NONE);
            assertEquals(expectedAnchors[tier], p.anchors(), "tier " + tier + " anchor count");
            for (long seed = 0; seed < 100; seed++) {
                RitualPattern pat = PatternGenerator.generate(p, seed);
                assertTrue(PatternValidator.validate(pat, p).isEmpty(), "tier " + tier + " seed " + seed);
                assertEquals(100.0, ScoreEngine.score(pat, p, Autoplay.perfect(pat)).finalScore(), 1e-9);
            }
        }
    }

    private static ClientRitual.Host noopHost() {
        return new ClientRitual.Host() {
            @Override public void sendInputs(int sequence, List<InputRecord> inputs, boolean complete) {}
            @Override public void cancel() {}
            @Override public void finished(ClientRitual ritual, ScoreResult localResult) {}
        };
    }
}
