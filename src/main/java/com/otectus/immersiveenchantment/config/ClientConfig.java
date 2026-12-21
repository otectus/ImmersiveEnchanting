package com.otectus.immersiveenchantment.config;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Presentation and accessibility settings. Only {@link #TIMING_ASSIST} affects scoring, and the server caps it.
 * Binding keys are ordinary key mappings (Options > Controls > Immersive Enchantment).
 */
public final class ClientConfig {
    public static final ForgeConfigSpec SPEC;

    public enum RitualLayout { RADIAL, CLASSIC_LANES }

    public enum TablePresentation { AUTO, CINEMATIC, SCREEN }

    public enum CameraMode { SMOOTH, INSTANT, NO_CAMERA }

    public static final ForgeConfigSpec.EnumValue<TablePresentation> TABLE_PRESENTATION;
    public static final ForgeConfigSpec.EnumValue<CameraMode> CAMERA_MODE;
    public static final ForgeConfigSpec.DoubleValue REACTION_INTENSITY;
    public static final ForgeConfigSpec.BooleanValue REDUCED_FLASH;
    public static final ForgeConfigSpec.BooleanValue SHOW_FIRST_PERSON_HAND;
    public static final ForgeConfigSpec.BooleanValue SHOW_DECORATIVE_SHELL;

    public static final ForgeConfigSpec.EnumValue<RitualLayout> RITUAL_LAYOUT;
    public static final ForgeConfigSpec.BooleanValue REDUCED_MOTION;
    public static final ForgeConfigSpec.BooleanValue SCREEN_SHAKE;
    public static final ForgeConfigSpec.DoubleValue BACKGROUND_DIM;
    public static final ForgeConfigSpec.BooleanValue SHOW_NUMERIC_SCORE;
    public static final ForgeConfigSpec.BooleanValue SHOW_TIMING_LABELS;
    public static final ForgeConfigSpec.BooleanValue HIGH_CONTRAST_RUNES;
    public static final ForgeConfigSpec.BooleanValue COLORBLIND_SAFE_MODE;
    public static final ForgeConfigSpec.DoubleValue RITUAL_SOUND_VOLUME;
    public static final ForgeConfigSpec.BooleanValue METRONOME_CUE;
    public static final ForgeConfigSpec.DoubleValue APPROACH_TIME_MULTIPLIER;
    public static final ForgeConfigSpec.DoubleValue TIMING_ASSIST;
    public static final ForgeConfigSpec.BooleanValue SHOW_OFFER_COMPLEXITY;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.comment("Ritual presentation. None of these change scoring except timingAssist.").push("ritual");
        TABLE_PRESENTATION = b.comment("AUTO: use the world-space living grimoire on supported tables and fall back cleanly when needed.",
                        "CINEMATIC: request the world-space table view and explain if unavailable.",
                        "SCREEN: use the classic screen and protected overlay presentation.")
                .defineEnum("tablePresentation", TablePresentation.AUTO);
        CAMERA_MODE = b.comment("SMOOTH: ease the camera smoothly to the working and overhead play views.",
                        "INSTANT: cut directly to unobstructed poses without camera glide.",
                        "NO_CAMERA: keep the player's own eye-level view when readable.")
                .defineEnum("cameraMode", CameraMode.SMOOTH);
        REACTION_INTENSITY = b.comment("Intensity multiplier for lane-colored item pulses during play (0.25-1.5).")
                .defineInRange("reactionIntensity", 1.0, 0.25, 1.5);
        SHOW_FIRST_PERSON_HAND = b.comment("Show a brief translucent sleeve/hand entering during item and fuel placement.")
                .define("showFirstPersonHand", true);
        SHOW_DECORATIVE_SHELL = b.comment("Draw the table rim, cradle and socket overlay (disable if a resource pack remodels the table).")
                .define("showDecorativeShell", true);
        RITUAL_LAYOUT = b.comment("RADIAL: runes travel from the sigil to four anchors on a binding ring (screen mode).",
                        "CLASSIC_LANES: runes fall down four vertical lanes to a binding line (screen mode). Same patterns and scoring.")
                .defineEnum("ritualLayout", RitualLayout.RADIAL);
        APPROACH_TIME_MULTIPLIER = b.comment("How long each rune is visible before it must be bound. Higher gives more reading time; timing is unchanged.")
                .defineInRange("approachTimeMultiplier", 1.0, 0.5, 2.0);
        BACKGROUND_DIM = b.comment("How strongly the enchanting screen is dimmed behind the ritual in screen mode (0 = not at all, 1 = black).")
                .defineInRange("backgroundDim", 0.55, 0.0, 1.0);
        SHOW_NUMERIC_SCORE = b.define("showNumericScore", true);
        SHOW_TIMING_LABELS = b.comment("Show Perfect/Good/Graze/Miss beside the anchors.").define("showTimingLabels", true);
        SHOW_OFFER_COMPLEXITY = b.comment("Show the complexity gauge beside enchanting offers when the server allows previews.")
                .define("showOfferComplexity", true);
        b.pop();

        b.comment("Accessibility").push("accessibility");
        REDUCED_MOTION = b.comment("Static working poses, instant transitions, no pulses, no shard particles or decorative sway.").define("reducedMotion", false);
        REDUCED_FLASH = b.comment("Soften rapid luminance peaks on item strikes while keeping relative brightness and shape cues.").define("reducedFlash", false);
        SCREEN_SHAKE = b.comment("A very small jolt of the legacy screen-mode circle on a miss. Never moves the world camera.").define("screenShake", false);
        HIGH_CONTRAST_RUNES = b.comment("White runes with dark outlines and brighter anchors.").define("highContrastRunes", false);
        COLORBLIND_SAFE_MODE = b.comment("Use the Okabe-Ito palette for the four runes. Runes always differ by shape as well as color.")
                .define("colorblindSafeMode", true);
        RITUAL_SOUND_VOLUME = b.defineInRange("ritualSoundVolume", 1.0, 0.0, 1.0);
        METRONOME_CUE = b.comment("A soft tick on every beat of the ritual, not just the count-in.").define("metronomeCue", false);
        TIMING_ASSIST = b.comment("Widen your timing windows by up to this factor. The server caps it (maxClientTimingAssist, default 1.25).")
                .defineInRange("timingAssist", 1.0, 1.0, 1.5);
        b.pop();
        SPEC = b.build();
    }

    public static boolean get(ForgeConfigSpec.BooleanValue value) {
        return SPEC.isLoaded() ? value.get() : value.getDefault();
    }

    public static double get(ForgeConfigSpec.DoubleValue value) {
        return SPEC.isLoaded() ? value.get() : value.getDefault();
    }

    public static RitualLayout layout() {
        return SPEC.isLoaded() ? RITUAL_LAYOUT.get() : RITUAL_LAYOUT.getDefault();
    }

    public static TablePresentation presentation() {
        return SPEC.isLoaded() ? TABLE_PRESENTATION.get() : TABLE_PRESENTATION.getDefault();
    }

    public static CameraMode cameraMode() {
        return SPEC.isLoaded() ? CAMERA_MODE.get() : CAMERA_MODE.getDefault();
    }

    private ClientConfig() {}
}
