package com.otectus.immersiveenchantment.client;

import com.otectus.immersiveenchantment.config.ClientConfig;
import com.otectus.immersiveenchantment.registry.ModSounds;
import com.otectus.immersiveenchantment.ritual.Judgement;
import com.otectus.immersiveenchanting.ritual.OutcomeBand;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;

import java.util.ArrayDeque;

/**
 * Ritual and table UI sounds with voice limiting so rapid passages stay crisp and never stack duplicate voices.
 * Every sound mirrors visible feedback on the table and item.
 */
public final class RitualSounds {
    private static final float[] LANE_PITCH = {0.89F, 1.0F, 1.12F, 1.26F};
    private static final int MAX_ACTIVE_VOICES = 6;
    private static final ArrayDeque<SoundInstance> ACTIVE = new ArrayDeque<>();
    private static long lastMissSoundMs = -10_000L;

    public static void play(SoundEvent sound, float pitch) {
        play(sound, pitch, 1.0F);
    }

    public static void play(SoundEvent sound, float pitch, float gain) {
        float volume = (float) ClientConfig.get(ClientConfig.RITUAL_SOUND_VOLUME) * gain;
        if (volume <= 0.001F) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getSoundManager() == null) return;
        pruneAndCap(mc);
        SimpleSoundInstance inst = SimpleSoundInstance.forUI(sound, pitch, Math.min(1.0F, volume));
        ACTIVE.addLast(inst);
        mc.getSoundManager().play(inst);
    }

    public static void judgement(Judgement judgement, int lane) {
        float pitch = lanePitch(lane);
        switch (judgement) {
            case PERFECT -> play(ModSounds.RUNE_PERFECT.get(), pitch, 0.95F);
            case GOOD -> play(ModSounds.RUNE_GOOD.get(), pitch, 0.85F);
            case GRAZE -> play(ModSounds.RUNE_GRAZE.get(), pitch, 0.72F);
            case MISS -> missCue();
        }
    }

    /** One blended pitch for the entire chord. */
    public static void chordJudgement(Judgement judgement, int laneA, int laneB) {
        if (judgement == Judgement.MISS) {
            missCue();
            return;
        }
        SoundEvent ev = switch (judgement) {
            case PERFECT -> ModSounds.RUNE_PERFECT.get();
            case GOOD -> ModSounds.RUNE_GOOD.get();
            case GRAZE -> ModSounds.RUNE_GRAZE.get();
            case MISS -> ModSounds.RUNE_MISS.get();
        };
        float gain = switch (judgement) {
            case PERFECT -> 0.72F;
            case GOOD -> 0.64F;
            case GRAZE -> 0.54F;
            case MISS -> 0.45F;
        };
        play(ev, (lanePitch(laneA) + lanePitch(laneB)) * 0.5F, gain);
    }

    public static void holdStart(int lane) {
        play(ModSounds.HOLD_PULSE.get(), lanePitch(lane), 0.78F);
    }

    public static void holdComplete(Judgement judgement, int lane) {
        if (judgement == Judgement.MISS) {
            missCue();
            return;
        }
        play(ModSounds.HOLD_RELEASE.get(), lanePitch(lane), judgement == Judgement.PERFECT ? 0.90F : 0.76F);
    }

    public static void stray(int lane) {
        play(ModSounds.RUNE_STRAY.get(), lanePitch(lane), 0.42F);
    }

    /** Soft muted miss cue (~6-10 dB below a Good attack), deduplicated within 35 ms. */
    private static void missCue() {
        long now = System.currentTimeMillis();
        if (now - lastMissSoundMs < 35L) return;
        lastMissSoundMs = now;
        play(ModSounds.RUNE_MISS.get(), 1.0F, 0.48F);
    }

    public static void result(OutcomeBand band) {
        switch (band) {
            case PERFECT -> play(ModSounds.RITUAL_PERFECT.get(), 1.0F, 0.95F);
            case STABLE -> play(ModSounds.RITUAL_SUCCESS.get(), 1.0F, 0.90F);
            case FRAYED, WEAK -> play(ModSounds.RITUAL_FRAYED.get(), 1.0F, 0.85F);
            case FAILED, SHATTERED -> play(ModSounds.RITUAL_FAILURE.get(), 1.0F, 0.80F);
        }
    }

    public static void tablePlace(boolean isBook) {
        play(isBook ? ModSounds.TABLE_PLACE_BOOK.get() : ModSounds.TABLE_PLACE_ITEM.get(), 1.0F, 0.85F);
    }

    public static void tableSeatFuel(int filledCount) {
        play(ModSounds.TABLE_SEAT_FUEL.get(), 0.92F + 0.08F * Math.min(3, Math.max(0, filledCount)), 0.82F);
    }

    public static void tableTake() {
        play(ModSounds.TABLE_TAKE.get(), 1.0F, 0.80F);
    }

    public static void tablePage() {
        play(ModSounds.TABLE_PAGE.get(), 1.0F, 0.72F);
    }

    public static void tableBookmark(int offer) {
        play(ModSounds.TABLE_BOOKMARK.get(), 0.94F + 0.07F * Math.max(0, Math.min(2, offer)), 0.78F);
    }

    public static void tableSeal() {
        play(ModSounds.TABLE_SEAL.get(), 1.0F, 0.92F);
    }

    public static void stopAll() {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.getSoundManager() != null) {
            for (SoundInstance inst : ACTIVE) mc.getSoundManager().stop(inst);
        }
        ACTIVE.clear();
    }

    private static float lanePitch(int lane) {
        return lane >= 0 && lane < LANE_PITCH.length ? LANE_PITCH[lane] : 1.0F;
    }

    private static void pruneAndCap(Minecraft mc) {
        ACTIVE.removeIf(s -> !mc.getSoundManager().isActive(s));
        while (ACTIVE.size() >= MAX_ACTIVE_VOICES) {
            SoundInstance oldest = ACTIVE.pollFirst();
            if (oldest != null) mc.getSoundManager().stop(oldest);
        }
    }

    private RitualSounds() {}
}
