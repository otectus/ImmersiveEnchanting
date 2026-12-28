package com.otectus.immersiveenchantment.client;

import com.otectus.immersiveenchantment.config.ClientConfig;
import com.otectus.immersiveenchantment.registry.ModSounds;
import com.otectus.immersiveenchantment.ritual.EventType;
import com.otectus.immersiveenchantment.ritual.InputRecord;
import com.otectus.immersiveenchantment.ritual.Judgement;
import com.otectus.immersiveenchantment.ritual.RitualEvent;
import com.otectus.immersiveenchantment.ritual.RitualParams;
import com.otectus.immersiveenchantment.ritual.RitualPattern;
import com.otectus.immersiveenchantment.ritual.ScoreEngine;
import com.otectus.immersiveenchantment.ritual.ScoreResult;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

/**
 * A ritual being played on this client. Owns the ritual clock (started when the ritual arrives), records binding
 * inputs, judges them locally with the same {@link ScoreEngine} the server will use, sends inputs in small chunks
 * through its {@link Host}, and publishes typed once-only {@link ReactionEvent}s for world and item feedback.
 * Render thread only.
 */
public final class ClientRitual {
    /** Where inputs go and what happens at the end: the server for real rituals, nothing for practice. */
    public interface Host {
        void sendInputs(int sequence, List<InputRecord> inputs, boolean complete);

        void cancel();

        void finished(ClientRitual ritual, ScoreResult localResult);
    }

    public enum ReactionKind {
        HIT,
        MISS,
        STRAY,
        HOLD_START,
        HOLD_BROKEN,
        HOLD_COMPLETE,
        CHORD_PRIME,
        CHORD_PARTIAL
    }

    /**
     * Typed presentation event emitted exactly once per scoring transition (or chord prime / stray press).
     * {@code occurredAtMs} preserves the authoritative scoring time (e.g. deadline for a missed note), while
     * {@code displayStartMs} records the frame time when the client observed it so frame stalls still show a crisp onset.
     */
    public record ReactionEvent(long generation, long sequence, int eventIndex, int laneMask, int acceptedMask,
                                Judgement judgement, ReactionKind kind, long occurredAtMs, long displayStartMs,
                                int timingErrorMs) {}

    public record Flash(int lane, Judgement judgement, long atMs, boolean broken) {}

    public record Label(int lane, Judgement judgement, long atMs) {}

    private static final AtomicLong GENERATIONS = new AtomicLong(1);
    private static final int FLUSH_COUNT = 64;
    private static final int FLUSH_INTERVAL_MS = 1500;
    /** Time after the last rune before the ritual closes itself. */
    private static final int END_PADDING_MS = 350;
    private static final int MAX_RETAINED_REACTIONS = 64;

    public final long generation;
    public final RitualParams params;
    public final RitualPattern pattern;
    public final ScoreEngine engine;
    public final ResourceLocation theme;
    @Nullable
    public final Component clue;
    public final int containerId;
    private final Host host;
    private final LongSupplier clockMs;
    private final List<InputRecord> pending = new ArrayList<>();
    private int sequence;
    private long lastFlushMs;
    private final boolean[] down = new boolean[RitualParams.MAX_ANCHORS];
    private boolean finished;
    private ScoreResult localResult;
    private int lastBeat = -1;
    private long reactionSeq;
    private boolean audioEnabled = true;

    /** Release held lanes while the game window is unfocused. Automated input (the smoke test) turns this off. */
    public boolean releaseOnFocusLoss = true;
    public double resonance = 0.5;
    public long lastMissAtMs = -10_000;
    public long escArmedUntilMs = -1;
    public final long[] lanePressedAtMs = {-10_000, -10_000, -10_000, -10_000};
    public final List<Flash> flashes = new ArrayList<>();
    public final List<Label> labels = new ArrayList<>();
    private final List<ReactionEvent> reactions = new ArrayList<>();

    public ClientRitual(RitualParams params, RitualPattern pattern, ResourceLocation theme, @Nullable Component clue, int containerId, Host host) {
        this(params, pattern, theme, clue, containerId, host, monotonicFromNow());
    }

    public ClientRitual(RitualParams params, RitualPattern pattern, ResourceLocation theme, @Nullable Component clue,
                        int containerId, Host host, LongSupplier clockMs) {
        this.generation = GENERATIONS.getAndIncrement();
        this.params = params;
        this.pattern = pattern;
        this.engine = new ScoreEngine(pattern, params);
        this.theme = theme;
        this.clue = clue;
        this.containerId = containerId;
        this.host = host;
        this.clockMs = clockMs;
    }

    private static LongSupplier monotonicFromNow() {
        long startNanos = System.nanoTime();
        return () -> (System.nanoTime() - startNanos) / 1_000_000L;
    }

    /** For deterministic headless fixtures where Minecraft's SoundManager is unavailable. */
    public void setAudioEnabled(boolean enabled) {
        this.audioEnabled = enabled;
    }

    public long nowMs() {
        return clockMs.getAsLong();
    }

    public boolean isFinished() {
        return finished;
    }

    @Nullable
    public ScoreResult localResult() {
        return localResult;
    }

    public boolean inCountIn() {
        return nowMs() < pattern.countInMs();
    }

    public boolean isDown(int lane) {
        return lane >= 0 && lane < down.length && down[lane];
    }

    /** Milliseconds a rune is visible before its binding time. */
    public double approachMs() {
        double base = Math.max(900.0, Math.min(2200.0, pattern.beatMs() * 2.5));
        return base * ClientConfig.get(ClientConfig.APPROACH_TIME_MULTIPLIER);
    }

    /** Snapshot of recent typed reaction events for renderers and tests. */
    public List<ReactionEvent> reactions() {
        return List.copyOf(reactions);
    }

    /** Returns all reaction events emitted with {@code sequence > afterSequence}, in emission order. */
    public List<ReactionEvent> reactionsAfter(long afterSequence) {
        List<ReactionEvent> out = new ArrayList<>();
        for (ReactionEvent ev : reactions) {
            if (ev.sequence() > afterSequence) out.add(ev);
        }
        return out;
    }

    // ---- input ----------------------------------------------------------------------------------------------------

    public void press(int lane) {
        if (finished || lane < 0 || lane >= pattern.anchors() || down[lane]) return;
        int t = (int) nowMs();
        down[lane] = true;
        lanePressedAtMs[lane] = t;
        pending.add(new InputRecord(t, lane, true));

        // Capture chord state before pressing so we can emit a single CHORD_PRIME when the first half lands.
        int primedCandidate = findUnprimedChordForLane(lane, t);
        int beforeMask = primedCandidate >= 0 ? engine.chordPresses(primedCandidate) : 0;

        List<ScoreEngine.Feedback> fb = engine.press(lane, t);
        feedback(fb, t);

        if (primedCandidate >= 0 && engine.judgementOf(primedCandidate) == null) {
            int afterMask = engine.chordPresses(primedCandidate);
            if (afterMask != beforeMask && afterMask != 3) {
                RitualEvent e = pattern.events().get(primedCandidate);
                int error = Math.abs(t - e.timeMs());
                Judgement j = error <= params.perfectMs() ? Judgement.PERFECT
                        : error <= params.goodMs() ? Judgement.GOOD : Judgement.GRAZE;
                emitReaction(primedCandidate, 1 << lane, 1 << lane, j, ReactionKind.CHORD_PRIME, t, t, error);
            }
        }
    }

    public void release(int lane) {
        if (finished || lane < 0 || lane >= pattern.anchors() || !down[lane]) return;
        int t = (int) nowMs();
        down[lane] = false;
        pending.add(new InputRecord(t, lane, false));
        feedback(engine.release(lane, t), t);
    }

    /** Called once per frame. */
    public void update() {
        if (finished) return;
        long now = nowMs();
        // GLFW sends key releases when the window loses focus; this also covers mouse-bound lanes.
        if (releaseOnFocusLoss && Minecraft.getInstance() != null && !Minecraft.getInstance().isWindowActive()) {
            for (int lane = 0; lane < pattern.anchors(); lane++) if (down[lane]) release(lane);
        }
        feedback(engine.advance((int) now), now);
        beats(now);
        if (pending.size() >= FLUSH_COUNT || (!pending.isEmpty() && now - lastFlushMs >= FLUSH_INTERVAL_MS)) flush(false);
        if (now >= (long) pattern.endMs() + params.grazeMs() + END_PADDING_MS) finish();
    }

    /** Ends the ritual: releases held keys, scores locally, sends the final chunk. */
    public void finish() {
        if (finished) return;
        for (int lane = 0; lane < pattern.anchors(); lane++) if (down[lane]) release(lane);
        long now = nowMs();
        feedback(engine.advance((int) now), now);
        finished = true;
        localResult = engine.finish();
        flush(true);
        host.finished(this, localResult);
    }

    /** The player backed out (the host decides whether it is free). */
    public void abandon() {
        if (finished) return;
        finished = true;
        host.cancel();
    }

    private void flush(boolean complete) {
        if (pending.isEmpty() && !complete) return;
        List<InputRecord> chunk = List.copyOf(pending);
        pending.clear();
        lastFlushMs = nowMs();
        host.sendInputs(sequence++, chunk, complete);
    }

    private void beats(long now) {
        int beat = (int) Math.floor(now / pattern.beatMs());
        if (beat == lastBeat) return;
        lastBeat = beat;
        boolean countIn = now < pattern.countInMs();
        if (audioEnabled && (countIn || (ClientConfig.get(ClientConfig.METRONOME_CUE) && now <= pattern.endMs()))) {
            RitualSounds.play(ModSounds.COUNT_TICK.get(), countIn ? 1.0F : 0.8F);
        }
    }

    private int findUnprimedChordForLane(int lane, int timeMs) {
        int best = -1;
        int bestDelta = Integer.MAX_VALUE;
        for (RitualEvent e : pattern.events()) {
            int i = e.index();
            if (engine.judgementOf(i) != null || e.type() != EventType.CHORD || !e.usesLane(lane)) continue;
            int mask = engine.chordPresses(i);
            boolean already = lane == e.laneA() ? (mask & 1) != 0 : (mask & 2) != 0;
            if (already) continue;
            int delta = Math.abs(timeMs - e.timeMs());
            if (delta <= params.grazeMs() && delta < bestDelta) {
                best = i;
                bestDelta = delta;
            }
        }
        return best;
    }

    // ---- presentation state ---------------------------------------------------------------------------------------

    private void feedback(List<ScoreEngine.Feedback> list, long displayNowMs) {
        for (ScoreEngine.Feedback f : list) {
            RitualEvent e = f.eventIndex() >= 0 && f.eventIndex() < pattern.events().size()
                    ? pattern.events().get(f.eventIndex()) : null;
            int laneMask = e != null ? e.laneMask() : (1 << f.lane());
            int timingError = e != null ? Math.abs(f.timeMs() - (f.kind() == ScoreEngine.Kind.HOLD_COMPLETE ? e.endMs() : e.timeMs())) : 0;

            switch (f.kind()) {
                case HIT -> {
                    emitReaction(f.eventIndex(), laneMask, laneMask, f.judgement(), ReactionKind.HIT, f.timeMs(), displayNowMs, timingError);
                    for (int lane : lanesOf(e, f.lane())) {
                        flashes.add(new Flash(lane, f.judgement(), displayNowMs, false));
                    }
                    labels.add(new Label(e != null && e.type() == EventType.CHORD ? e.laneA() : f.lane(), f.judgement(), displayNowMs));
                    if (audioEnabled) {
                        if (e != null && e.type() == EventType.CHORD) {
                            RitualSounds.chordJudgement(f.judgement(), e.laneA(), e.laneB());
                        } else {
                            RitualSounds.judgement(f.judgement(), f.lane());
                        }
                    }
                    resonance += resonanceDelta(f.judgement());
                }
                case HOLD_COMPLETE -> {
                    emitReaction(f.eventIndex(), laneMask, laneMask, f.judgement(), ReactionKind.HOLD_COMPLETE, f.timeMs(), displayNowMs, timingError);
                    flashes.add(new Flash(f.lane(), f.judgement(), displayNowMs, false));
                    labels.add(new Label(f.lane(), f.judgement(), displayNowMs));
                    if (audioEnabled) RitualSounds.holdComplete(f.judgement(), f.lane());
                    resonance += resonanceDelta(f.judgement());
                }
                case CHORD_PARTIAL -> {
                    int acceptedMask = 1 << f.lane();
                    emitReaction(f.eventIndex(), laneMask, acceptedMask, f.judgement(), ReactionKind.CHORD_PARTIAL, f.timeMs(), displayNowMs, timingError);
                    for (int lane : lanesOf(e, f.lane())) {
                        boolean accepted = lane == f.lane();
                        if (!accepted) labels.add(new Label(lane, Judgement.MISS, displayNowMs));
                        flashes.add(new Flash(lane, accepted ? f.judgement() : Judgement.MISS, displayNowMs, !accepted));
                    }
                    labels.add(new Label(f.lane(), f.judgement(), displayNowMs));
                    if (audioEnabled) RitualSounds.judgement(f.judgement(), f.lane());
                    resonance += resonanceDelta(f.judgement());
                }
                case HOLD_START -> {
                    emitReaction(f.eventIndex(), laneMask, laneMask, f.judgement(), ReactionKind.HOLD_START, f.timeMs(), displayNowMs, timingError);
                    flashes.add(new Flash(f.lane(), f.judgement(), displayNowMs, false));
                    if (audioEnabled) RitualSounds.holdStart(f.lane());
                }
                case HOLD_BROKEN -> {
                    boolean isMiss = f.judgement() == Judgement.MISS;
                    emitReaction(f.eventIndex(), laneMask, isMiss ? 0 : laneMask, f.judgement(), ReactionKind.HOLD_BROKEN, f.timeMs(), displayNowMs, timingError);
                    if (isMiss) {
                        crack(f.lane(), displayNowMs);
                        lastMissAtMs = displayNowMs;
                    } else {
                        flashes.add(new Flash(f.lane(), f.judgement(), displayNowMs, true));
                    }
                    labels.add(new Label(f.lane(), f.judgement(), displayNowMs));
                    if (audioEnabled) RitualSounds.judgement(isMiss ? Judgement.MISS : f.judgement(), f.lane());
                    resonance -= isMiss ? 0.06 : 0.03;
                }
                case MISS -> {
                    emitReaction(f.eventIndex(), laneMask, 0, Judgement.MISS, ReactionKind.MISS, f.timeMs(), displayNowMs, timingError);
                    for (int lane : lanesOf(e, f.lane())) crack(lane, displayNowMs);
                    labels.add(new Label(e != null ? e.laneA() : f.lane(), Judgement.MISS, displayNowMs));
                    if (audioEnabled) RitualSounds.judgement(Judgement.MISS, f.lane());
                    resonance -= 0.09;
                    lastMissAtMs = displayNowMs;
                }
                case STRAY -> {
                    emitReaction(-1, 1 << f.lane(), 0, Judgement.MISS, ReactionKind.STRAY, f.timeMs(), displayNowMs, 0);
                    crack(f.lane(), displayNowMs);
                    if (audioEnabled) RitualSounds.stray(f.lane());
                    resonance -= 0.02;
                }
            }
            resonance = Math.max(0.0, Math.min(1.0, resonance));
        }
        flashes.removeIf(fl -> displayNowMs - fl.atMs() > 500);
        labels.removeIf(l -> displayNowMs - l.atMs() > 650);
    }

    private void emitReaction(int eventIndex, int laneMask, int acceptedMask, Judgement judgement,
                              ReactionKind kind, long occurredAtMs, long displayStartMs, int timingErrorMs) {
        reactions.add(new ReactionEvent(generation, ++reactionSeq, eventIndex, laneMask, acceptedMask,
                judgement, kind, occurredAtMs, displayStartMs, timingErrorMs));
        if (reactions.size() > MAX_RETAINED_REACTIONS) {
            reactions.remove(0);
        }
    }

    private static double resonanceDelta(Judgement j) {
        return switch (j) {
            case PERFECT -> 0.035;
            case GOOD -> 0.025;
            case GRAZE -> 0.005;
            case MISS -> -0.09;
        };
    }

    private static int[] lanesOf(@Nullable RitualEvent e, int fallback) {
        if (e == null) return new int[]{fallback};
        return e.laneB() >= 0 ? new int[]{e.laneA(), e.laneB()} : new int[]{e.laneA()};
    }

    private void crack(int lane, long now) {
        flashes.add(new Flash(lane, Judgement.MISS, now, true));
    }

}
