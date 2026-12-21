package com.otectus.immersiveenchantment.client.render.table;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import com.otectus.immersiveenchantment.client.ClientRitual;
import com.otectus.immersiveenchantment.client.ClientRitual.ReactionEvent;
import com.otectus.immersiveenchantment.client.ClientRitual.ReactionKind;
import com.otectus.immersiveenchantment.client.ResultView;
import com.otectus.immersiveenchantment.client.render.Palette;
import com.otectus.immersiveenchantment.config.ClientConfig;
import com.otectus.immersiveenchantment.ritual.Judgement;
import com.otectus.immersiveenchanting.ritual.OutcomeBand;
import com.otectus.immersiveenchantment.ritual.RitualEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BookItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.WritableBookItem;
import net.minecraft.world.item.WrittenBookItem;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Renders the real target item on the enchanting table and turns the item's own visible silhouette into the primary
 * feedback surface for every tap, hold, chord, miss and final binding.
 *
 * <p>Consumes {@link ClientRitual.ReactionEvent}s exactly once per {@code (generation, sequence)}. Never rescores,
 * never replays audio, never mutates ItemStack NBT or block lighting.
 */
public final class ItemReactionRenderer {
    /** Deep red exclusively reserved for missed-note failure feedback on the item. */
    public static final int MISS_RED_RGB = 0xE04445;

    /** Proposed peak visual weights per scoring grade (strictly separated: Perfect > Good > Graze > idle). */
    public static final float PEAK_PERFECT = 1.00F;
    public static final float PEAK_GOOD = 0.68F;
    public static final float PEAK_GRAZE = 0.36F;
    public static final float PEAK_MISS = 0.68F;

    /** Pure reaction state machine, unit-testable without OpenGL. */
    public static final class ReactionState {
        public record Pulse(long sequence, int eventIndex, int laneMask, int acceptedMask, Judgement judgement,
                            ReactionKind kind, long startMs, long durationMs, float peak, int anchors) {
            public float envelope(long nowMs) {
                long age = nowMs - startMs;
                if (age < 0L || age >= durationMs) return 0.0F;
                float t = age / (float) durationMs;
                // Instant crisp onset on first frame, smooth exponential-like falloff.
                return peak * (1.0F - t) * (1.0F - 0.35F * t);
            }
        }

        public record Sample(float r, float g, float b, float alpha, boolean isMiss, float coreHighlight) {}

        private static final int MAX_PULSES = 24;
        private long activeGeneration = -1L;
        private long lastConsumedSeq = 0L;
        private final List<Pulse> pulses = new ArrayList<>();
        private final boolean[] holdingLane = new boolean[4];
        private int activeAnchors = 4;

        /** Authoritative final binding sweep state. */
        private long finishStartMs = -1L;
        @Nullable private OutcomeBand finishBand;
        private boolean finishBoundAnything;
        private int finishThemeRgb = 0xE5C887;

        public void reset() {
            activeGeneration = -1L;
            lastConsumedSeq = 0L;
            pulses.clear();
            java.util.Arrays.fill(holdingLane, false);
            finishStartMs = -1L;
            finishBand = null;
            finishBoundAnything = false;
        }

        public void clearFinish() {
            finishStartMs = -1L;
            finishBand = null;
            finishBoundAnything = false;
        }

        public void triggerFinish(OutcomeBand band, boolean boundAnything, int themeRgb, long nowMs) {
            pulses.clear();
            java.util.Arrays.fill(holdingLane, false);
            finishStartMs = nowMs;
            finishBand = band;
            finishBoundAnything = boundAnything;
            finishThemeRgb = themeRgb;
        }

        /** Consumes any newly emitted typed reactions from {@code ritual}, strictly once per sequence id. */
        public List<ReactionEvent> consume(ClientRitual ritual) {
            if (ritual.generation != activeGeneration) {
                activeGeneration = ritual.generation;
                lastConsumedSeq = 0L;
                pulses.clear();
                java.util.Arrays.fill(holdingLane, false);
                activeAnchors = ritual.pattern.anchors();
            }
            List<ReactionEvent> fresh = ritual.reactionsAfter(lastConsumedSeq);
            for (ReactionEvent ev : fresh) {
                lastConsumedSeq = Math.max(lastConsumedSeq, ev.sequence());
                ingest(ev, ritual.pattern.anchors());
            }
            // Keep sustained hold lights synchronized with engine state.
            java.util.Arrays.fill(holdingLane, false);
            for (RitualEvent e : ritual.pattern.events()) {
                if (ritual.engine.isHolding(e.index()) && e.laneA() >= 0 && e.laneA() < 4) {
                    holdingLane[e.laneA()] = true;
                }
            }
            prune(ritual.nowMs());
            return fresh;
        }

        /** Direct ingestion for unit tests without constructing a Minecraft client environment. */
        public void ingest(ReactionEvent ev, int anchors) {
            activeAnchors = anchors;
            switch (ev.kind()) {
                case HIT, HOLD_COMPLETE -> {
                    float peak = peakFor(ev.judgement());
                    long dur = durationFor(ev.judgement());
                    addPulse(new Pulse(ev.sequence(), ev.eventIndex(), ev.laneMask(), ev.acceptedMask(),
                            ev.judgement(), ev.kind(), ev.displayStartMs(), dur, peak, anchors));
                }
                case HOLD_START -> {
                    float peak = peakFor(ev.judgement()) * 0.85F;
                    addPulse(new Pulse(ev.sequence(), ev.eventIndex(), ev.laneMask(), ev.acceptedMask(),
                            ev.judgement(), ev.kind(), ev.displayStartMs(), 145L, peak, anchors));
                }
                case CHORD_PRIME -> {
                    // Light prime on the first accepted half before full chord resolves.
                    addPulse(new Pulse(ev.sequence(), ev.eventIndex(), ev.laneMask(), ev.acceptedMask(),
                            ev.judgement(), ev.kind(), ev.displayStartMs(), 130L, 0.34F, anchors));
                }
                case CHORD_PARTIAL -> {
                    // Weakened Graze sheen on the accepted side only.
                    addPulse(new Pulse(ev.sequence(), ev.eventIndex(), ev.laneMask(), ev.acceptedMask(),
                            Judgement.GRAZE, ev.kind(), ev.displayStartMs(), 115L, PEAK_GRAZE, anchors));
                }
                case HOLD_BROKEN -> {
                    if (ev.judgement() == Judgement.MISS) {
                        addPulse(new Pulse(ev.sequence(), ev.eventIndex(), ev.laneMask(), 0,
                                Judgement.MISS, ev.kind(), ev.displayStartMs(), 155L, PEAK_MISS, anchors));
                    } else {
                        addPulse(new Pulse(ev.sequence(), ev.eventIndex(), ev.laneMask(), ev.acceptedMask(),
                                Judgement.GRAZE, ev.kind(), ev.displayStartMs(), 110L, PEAK_GRAZE, anchors));
                    }
                }
                case MISS -> {
                    addPulse(new Pulse(ev.sequence(), ev.eventIndex(), ev.laneMask(), 0,
                            Judgement.MISS, ev.kind(), ev.displayStartMs(), 155L, PEAK_MISS, anchors));
                }
                case STRAY -> {
                    // Strays never emit a full-item failure pulse (contact-only tiny tick).
                }
            }
        }

        private void addPulse(Pulse p) {
            pulses.add(p);
            while (pulses.size() > MAX_PULSES) pulses.remove(0);
        }

        public void prune(long nowMs) {
            Iterator<Pulse> it = pulses.iterator();
            while (it.hasNext()) {
                Pulse p = it.next();
                if (nowMs - p.startMs() > p.durationMs()) it.remove();
            }
        }

        public List<Pulse> activePulses() {
            return List.copyOf(pulses);
        }

        public boolean hasAnyActive(long ritualNowMs, long wallNowMs) {
            if (finishBand != null && finishStartMs >= 0L && wallNowMs - finishStartMs <= 950L) return true;
            for (boolean h : holdingLane) if (h) return true;
            for (Pulse p : pulses) if (p.envelope(ritualNowMs) > 0.005F) return true;
            return false;
        }

        /**
         * Evaluates the bounded surface color & opacity at normalized item position {@code normX} in [-1..1]
         * (screen-left to screen-right across the item) and {@code normZ} in [-1..1] (far contact edge to near edge).
         *
         * <p>Two-key chords split cleanly across their two lane positions so both lane hues read simultaneously
         * without averaging into muddy grey/beige.
         */
        public Sample sample(double normX, double normZ, long ritualNowMs, long wallNowMs,
                             float intensityMult, boolean reducedFlash, int[] laneRgb) {
            // Authoritative final binding sweep overrides strike pulses after resolution.
            if (finishBand != null && finishStartMs >= 0L) {
                long age = wallNowMs - finishStartMs;
                if (age >= 0L && age <= 950L) {
                    return sampleFinish(normX, normZ, age, intensityMult, reducedFlash);
                }
            }

            float accR = 0F, accG = 0F, accB = 0F, accWeight = 0F;
            float peakAlpha = 0F;
            float coreHighlight = 0F;
            boolean anyMiss = false;

            // Low sustained feed light for active holds.
            for (int lane = 0; lane < activeAnchors && lane < 4; lane++) {
                if (!holdingLane[lane]) continue;
                double lx = laneNormX(lane, activeAnchors);
                float spatial = (float) Math.exp(-Math.pow((normX - lx) * 1.35, 2.0));
                float w = (0.20F + 0.14F * spatial) * intensityMult;
                int rgb = laneRgb[lane % laneRgb.length];
                accR += ((rgb >> 16) & 0xFF) / 255.0F * w;
                accG += ((rgb >> 8) & 0xFF) / 255.0F * w;
                accB += (rgb & 0xFF) / 255.0F * w;
                accWeight += w;
                peakAlpha = Math.max(peakAlpha, w);
            }

            for (Pulse p : pulses) {
                float env = p.envelope(ritualNowMs);
                if (env <= 0.004F) continue;
                float scaledEnv = reducedFlash ? env * 0.72F : env;
                scaledEnv = Math.min(1.0F, scaledEnv * intensityMult);

                boolean isMiss = p.judgement() == Judgement.MISS || p.kind() == ReactionKind.MISS;
                if (isMiss) {
                    anyMiss = true;
                    float w = scaledEnv * 1.08F;
                    accR += ((MISS_RED_RGB >> 16) & 0xFF) / 255.0F * w;
                    accG += ((MISS_RED_RGB >> 8) & 0xFF) / 255.0F * w;
                    accB += (MISS_RED_RGB & 0xFF) / 255.0F * w;
                    accWeight += w;
                    peakAlpha = Math.max(peakAlpha, Math.min(0.92F, scaledEnv * 1.08F));
                    continue;
                }

                // Determine lanes contributing to this hit (1 for tap/hold/partial, 2 for completed chord).
                int mask = p.acceptedMask() != 0 ? p.acceptedMask() : p.laneMask();
                int laneA = -1, laneB = -1;
                for (int l = 0; l < 4; l++) {
                    if ((mask & (1 << l)) != 0) {
                        if (laneA < 0) laneA = l;
                        else laneB = l;
                    }
                }
                if (laneA < 0) continue;

                // Wave propagates smoothly from far contact edge (normZ = -1) across the item (+1).
                float ageFrac = Math.min(1.0F, (ritualNowMs - p.startMs()) / (float) Math.max(1L, p.durationMs()));
                float waveCenter = -1.0F + ageFrac * 2.4F;
                float waveBoost = (float) Math.exp(-Math.pow((normZ - waveCenter) * 1.4, 2.0));

                if (laneB >= 0) {
                    // Two-key chord: assign each side its own crisp lane color (sharp split around midpoint).
                    double xA = laneNormX(laneA, p.anchors());
                    double xB = laneNormX(laneB, p.anchors());
                    double mid = 0.5 * (xA + xB);
                    float blendB = (float) Math.max(0.0, Math.min(1.0, (normX - (mid - 0.14)) / 0.28));
                    int rgbA = laneRgb[laneA % laneRgb.length];
                    int rgbB = laneRgb[laneB % laneRgb.length];
                    // Dominant lane owns this side cleanly so hues stay vivid and never muddy.
                    int dominant = blendB >= 0.5F ? rgbB : rgbA;
                    float edgeFactor = (float) (0.72 + 0.28 * waveBoost);
                    float w = scaledEnv * edgeFactor;
                    accR += ((dominant >> 16) & 0xFF) / 255.0F * w;
                    accG += ((dominant >> 8) & 0xFF) / 255.0F * w;
                    accB += (dominant & 0xFF) / 255.0F * w;
                    accWeight += w;
                    peakAlpha = Math.max(peakAlpha, scaledEnv * (0.68F + 0.24F * waveBoost));
                    if (p.judgement() == Judgement.PERFECT) {
                        coreHighlight = Math.max(coreHighlight, scaledEnv * 0.35F * waveBoost);
                    }
                } else {
                    int rgb = laneRgb[laneA % laneRgb.length];
                    double lx = laneNormX(laneA, p.anchors());
                    float localFocus = (float) Math.exp(-Math.pow((normX - lx) * 0.9, 2.0));
                    // Perfect washes the entire item; Good is slightly narrower; Graze is brief and uneven.
                    float baseSpread = switch (p.judgement()) {
                        case PERFECT -> 0.88F + 0.12F * waveBoost;
                        case GOOD -> 0.62F + 0.34F * localFocus * (0.6F + 0.4F * waveBoost);
                        case GRAZE -> 0.42F + 0.45F * localFocus * (0.5F + 0.5F * (float) Math.abs(Math.sin(normX * 7.0)));
                        case MISS -> 0.85F;
                    };
                    float w = scaledEnv * baseSpread;
                    accR += ((rgb >> 16) & 0xFF) / 255.0F * w;
                    accG += ((rgb >> 8) & 0xFF) / 255.0F * w;
                    accB += (rgb & 0xFF) / 255.0F * w;
                    accWeight += w;
                    peakAlpha = Math.max(peakAlpha, scaledEnv * baseSpread * 0.88F);
                    if (p.judgement() == Judgement.PERFECT) {
                        coreHighlight = Math.max(coreHighlight, scaledEnv * 0.32F * waveBoost);
                    }
                }
            }

            if (accWeight <= 1e-4F) {
                return new Sample(0F, 0F, 0F, 0F, false, 0F);
            }
            float r = Math.min(1.0F, accR / accWeight + coreHighlight * 0.45F);
            float g = Math.min(1.0F, accG / accWeight + coreHighlight * 0.45F);
            float b = Math.min(1.0F, accB / accWeight + coreHighlight * 0.45F);
            // Cap luminance/alpha so fast passages never wash white.
            float cap = reducedFlash ? 0.68F : 0.90F;
            float alpha = Math.min(cap, peakAlpha);
            return new Sample(r, g, b, alpha, anyMiss && accWeight > 0F, coreHighlight);
        }

        private Sample sampleFinish(double normX, double normZ, long ageMs, float intensityMult, boolean reducedFlash) {
            float t = ageMs / 950.0F;
            float fade = (float) Math.sin(Math.PI * Math.min(1.0F, t));
            if (!finishBoundAnything || finishBand == OutcomeBand.FAILED || finishBand == OutcomeBand.SHATTERED) {
                // Unbound / shattered: quiet muted red-violet retreat that dies out cleanly.
                float alpha = fade * (finishBand == OutcomeBand.SHATTERED ? 0.38F : 0.25F) * intensityMult;
                if (reducedFlash) alpha *= 0.65F;
                return new Sample(0.75F, 0.28F, 0.32F, Math.min(0.65F, alpha), true, 0F);
            }
            // Sweeping light wave across the item from left (-1) to right (+1).
            float sweepX = -1.3F + t * 2.6F;
            float bandWidth = switch (finishBand) {
                case PERFECT -> 0.95F;
                case STABLE -> 0.72F;
                case FRAYED -> 0.52F;
                default -> 0.35F;
            };
            float wave = (float) Math.exp(-Math.pow((normX - sweepX) / bandWidth, 2.0));
            float strength = switch (finishBand) {
                case PERFECT -> 0.88F;
                case STABLE -> 0.72F;
                case FRAYED -> 0.52F;
                default -> 0.38F;
            };
            int rgb = finishBand == OutcomeBand.PERFECT ? 0xFFE699 : finishThemeRgb;
            float r = ((rgb >> 16) & 0xFF) / 255.0F;
            float g = ((rgb >> 8) & 0xFF) / 255.0F;
            float b = (rgb & 0xFF) / 255.0F;
            float alpha = Math.min(reducedFlash ? 0.58F : 0.84F, fade * (0.28F + 0.72F * wave) * strength * intensityMult);
            return new Sample(r, g, b, alpha, false, finishBand == OutcomeBand.PERFECT ? wave * 0.25F : 0F);
        }

        public static float peakFor(Judgement j) {
            return switch (j) {
                case PERFECT -> PEAK_PERFECT;
                case GOOD -> PEAK_GOOD;
                case GRAZE -> PEAK_GRAZE;
                case MISS -> PEAK_MISS;
            };
        }

        public static long durationFor(Judgement j) {
            return switch (j) {
                case PERFECT -> 175L;
                case GOOD -> 142L;
                case GRAZE -> 108L;
                case MISS -> 155L;
            };
        }

        private static double laneNormX(int lane, int anchors) {
            if (anchors <= 3) {
                return switch (lane) {
                    case 0 -> -0.78;
                    case 1 -> 0.0;
                    default -> 0.78;
                };
            }
            return switch (lane) {
                case 0 -> -0.82;
                case 1 -> -0.27;
                case 2 -> 0.27;
                default -> 0.82;
            };
        }
    }

    private static final ReactionState STATE = new ReactionState();
    @Nullable private static TextureTarget customItemTarget;
    private static final int CUSTOM_RT_SIZE = 256;

    public static ReactionState state() {
        return STATE;
    }

    public static void reset() {
        STATE.reset();
    }

    public static void disposeTargets() {
        if (customItemTarget != null) {
            try {
                customItemTarget.destroyBuffers();
            } catch (RuntimeException ignored) {
            }
            customItemTarget = null;
        }
    }

    public static void syncFromFocus(@Nullable ClientRitual ritual, @Nullable ResultView finishResult, long finishStartMs, int themeRgb) {
        if (ritual != null) {
            STATE.clearFinish();
            STATE.consume(ritual);
        } else if (finishResult != null && finishStartMs >= 0L) {
            if (STATE.finishStartMs != finishStartMs) {
                STATE.triggerFinish(finishResult.band(), finishResult.boundAnything(), themeRgb, finishStartMs);
            }
        }
    }

    /**
     * Renders the real ItemStack on the table cradle in a shape-aware resting pose, then applies the silhouette-matched
     * emissive reaction layer over the actual item pixels when a hit, hold, miss or binding sweep is active.
     */
    public static void renderTargetItem(PoseStack pose, MultiBufferSource.BufferSource buffers, ItemStack stack,
                                        int packedLight, boolean playingPose, long ritualNowMs, long wallNowMs,
                                        boolean allowReactions) {
        if (stack.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        ItemRenderer itemRenderer = mc.getItemRenderer();
        BakedModel model = itemRenderer.getModel(stack, mc.level, null, 0);

        pose.pushPose();
        applyShapeAwarePose(pose, stack, model, playingPose);

        int[] laneRgb = {Palette.lane(0), Palette.lane(1), Palette.lane(2), Palette.lane(3)};
        float intensityMult = (float) ClientConfig.get(ClientConfig.REACTION_INTENSITY);
        if (playingPose && !TableRenderTypes.hasCustomShader()) intensityMult *= 0.20F;
        boolean reducedFlash = ClientConfig.get(ClientConfig.REDUCED_FLASH) || ClientConfig.get(ClientConfig.REDUCED_MOTION);
        boolean hasReaction = allowReactions && STATE.hasAnyActive(ritualNowMs, wallNowMs);

        if (!model.isCustomRenderer()) {
            // 1. Render actual item normally (base shading, foil, overrides, ItemColors).
            itemRenderer.render(stack, ItemDisplayContext.FIXED, false, pose, buffers, packedLight, OverlayTexture.NO_OVERLAY, model);
            buffers.endBatch();

            // 2. Depth-tested silhouette-matched reaction layer directly over occupied item texels.
            if (hasReaction) {
                renderBakedReactionPass(pose, buffers, stack, model, playingPose, ritualNowMs, wallNowMs, intensityMult, reducedFlash, laneRgb);
            }
        } else {
            // Custom / animated / multipart BEWLR item: single-draw capture + silhouette composite.
            renderCustomItemWithReaction(pose, buffers, itemRenderer, stack, model, packedLight,
                    hasReaction, ritualNowMs, wallNowMs, intensityMult, reducedFlash, laneRgb);
        }

        pose.popPose();
    }

    /**
     * Orients each item category cleanly inside the ~8.2 x 3.5 model-pixel target envelope without squashing square
     * items: swords and tools lie transversely along their long axis, books flat, armor front-facing, 3D blocks tilted.
     */
    public static void applyShapeAwarePose(PoseStack pose, ItemStack stack, BakedModel model, boolean playingPose) {
        // Bound model-authored FIXED magnification uniformly, including the matching silhouette pass.
        // Leave a little more room for the blade in play, where the wells intentionally overlap it.
        var scale = model.getTransforms().fixed.scale;
        float magnification = Math.max(Math.abs(scale.x), Math.max(Math.abs(scale.y), Math.abs(scale.z)));
        float limit = playingPose ? 1.08F : 1.0F;
        float baseScale = (playingPose ? 0.40F : 0.295F) / Math.max(1, magnification / limit);
        if (stack.getItem() instanceof SwordItem || stack.getItem() instanceof TieredItem || stack.getItem() instanceof DiggerItem
                || stack.getItem() instanceof TridentItem) {
            // ItemDisplayContext.FIXED applies a 180° Y mirror internally; combining XP(-90°) and ZP(+45°) places
            // the front face upward (+Y) and lies the diagonal sword blade transversely left-to-right across all lanes!
            pose.mulPose(Axis.XP.rotationDegrees(-90.0F));
            pose.mulPose(Axis.ZP.rotationDegrees(45.0F));
            pose.scale(baseScale * 1.16F, baseScale * 1.16F, baseScale * 1.16F);
        } else if (stack.getItem() instanceof BowItem || stack.getItem() instanceof CrossbowItem) {
            pose.mulPose(Axis.XP.rotationDegrees(-90.0F));
            pose.mulPose(Axis.ZP.rotationDegrees(-45.0F));
            pose.scale(baseScale * 0.96F, baseScale * 0.96F, baseScale * 0.96F);
        } else if (stack.getItem() instanceof BookItem || stack.getItem() instanceof EnchantedBookItem
                || stack.getItem() instanceof WritableBookItem || stack.getItem() instanceof WrittenBookItem
                || stack.is(Items.BOOK)) {
            // Books settle flat inside the near cradle without crowding the contact marks.
            pose.mulPose(Axis.XP.rotationDegrees(-78.0F));
            pose.scale(baseScale * 0.68F, baseScale * 0.68F, baseScale * 0.68F);
        } else if (stack.getItem() instanceof ArmorItem) {
            // Armor presents its upright front toward the player inside the cradle envelope.
            pose.mulPose(Axis.XP.rotationDegrees(-72.0F));
            pose.scale(baseScale * 0.72F, baseScale * 0.72F, baseScale * 0.72F);
        } else if (model.isGui3d()) {
            // Non-flat 3D items get a gentle tilt showing volume.
            pose.translate(0.0, 0.04, 0.0);
            pose.mulPose(Axis.XP.rotationDegrees(-18.0F));
            pose.mulPose(Axis.YP.rotationDegrees(22.0F));
            pose.scale(baseScale * 0.62F, baseScale * 0.62F, baseScale * 0.62F);
        } else {
            pose.mulPose(Axis.XP.rotationDegrees(-86.0F));
            pose.scale(baseScale * 0.72F, baseScale * 0.72F, baseScale * 0.72F);
        }
    }

    private static void renderBakedReactionPass(PoseStack pose, MultiBufferSource.BufferSource buffers,
                                                ItemStack stack, BakedModel rootModel, boolean playingPose,
                                                long ritualNowMs, long wallNowMs,
                                                float intensityMult, boolean reducedFlash, int[] laneRgb) {
        PoseStack.Pose callerPose = pose.last();
        pose.pushPose();
        try {
            // Mirror exact table-local item transforms from identity so normX/normZ are true screen-left..right and far..near.
            PoseStack localSpace = new PoseStack();
            applyShapeAwarePose(localSpace, stack, rootModel, playingPose);
            ForgeHooksClient.handleCameraTransforms(localSpace, rootModel, ItemDisplayContext.FIXED, false);
            localSpace.translate(-0.5F, -0.5F, -0.5F);
            Matrix4f itemLocalMat = localSpace.last().pose();

            BakedModel transformed = ForgeHooksClient.handleCameraTransforms(pose, rootModel, ItemDisplayContext.FIXED, false);
            pose.translate(-0.5F, -0.5F, -0.5F);
            VertexConsumer vc = buffers.getBuffer(TableRenderTypes.itemReaction(InventoryMenu.BLOCK_ATLAS));
            Matrix4f mat = pose.last().pose();
            RandomSource rand = RandomSource.create();

            for (BakedModel passModel : transformed.getRenderPasses(stack, true)) {
                for (Direction dir : Direction.values()) {
                    rand.setSeed(42L);
                    emitReactionQuads(mat, itemLocalMat, vc, passModel.getQuads(null, dir, rand, ModelData.EMPTY, null),
                            ritualNowMs, wallNowMs, intensityMult, reducedFlash, laneRgb);
                }
                rand.setSeed(42L);
                emitReactionQuads(mat, itemLocalMat, vc, passModel.getQuads(null, null, rand, ModelData.EMPTY, null),
                        ritualNowMs, wallNowMs, intensityMult, reducedFlash, laneRgb);
            }
            buffers.endBatch(TableRenderTypes.itemReaction(InventoryMenu.BLOCK_ATLAS));
        } finally {
            while (pose.last() != callerPose && !pose.clear()) pose.popPose();
        }
    }

    private static void emitReactionQuads(Matrix4f mat, Matrix4f itemLocalMat, VertexConsumer vc, List<BakedQuad> quads,
                                          long ritualNowMs, long wallNowMs,
                                          float intensityMult, boolean reducedFlash, int[] laneRgb) {
        if (quads.isEmpty()) return;
        Vector4f tmp = new Vector4f();
        Vector4f loc = new Vector4f();
        for (BakedQuad quad : quads) {
            int[] v = quad.getVertices();
            int stride = v.length / 4;
            if (stride < 6) continue;
            for (int i = 0; i < 4; i++) {
                int base = i * stride;
                float x = Float.intBitsToFloat(v[base]);
                float y = Float.intBitsToFloat(v[base + 1]);
                float z = Float.intBitsToFloat(v[base + 2]);
                float u = Float.intBitsToFloat(v[base + 4]);
                float vt = Float.intBitsToFloat(v[base + 5]);

                // True table-local coordinates around item center: -X = screen left, +X = screen right, -Z = far contact edge.
                loc.set(x, y, z, 1.0F).mul(itemLocalMat);
                double normX = Math.max(-1.0, Math.min(1.0, loc.x / 0.20));
                double normZ = Math.max(-1.0, Math.min(1.0, loc.z / 0.12));
                ReactionState.Sample s = STATE.sample(normX, normZ, ritualNowMs, wallNowMs, intensityMult, reducedFlash, laneRgb);

                tmp.set(x, y, z, 1.0F).mul(mat);
                vc.vertex(tmp.x, tmp.y, tmp.z)
                        .color(s.r(), s.g(), s.b(), s.alpha())
                        .uv(u, vt)
                        .endVertex();
            }
        }
    }

    /**
     * Captures a stateful custom item renderer ONCE into an offscreen RGBA+depth {@link TextureTarget} when a
     * reaction is active, restores all GL state in {@code finally}, and composites both the base item and its exact
     * alpha-silhouette tint over the table. Falls back cleanly to normal draw if offscreen target fails.
     */
    private static void renderCustomItemWithReaction(PoseStack pose, MultiBufferSource.BufferSource buffers,
                                                     ItemRenderer itemRenderer, ItemStack stack, BakedModel model,
                                                     int packedLight, boolean hasReaction,
                                                     long ritualNowMs, long wallNowMs,
                                                     float intensityMult, boolean reducedFlash, int[] laneRgb) {
        if (!hasReaction) {
            itemRenderer.render(stack, ItemDisplayContext.FIXED, false, pose, buffers, packedLight, OverlayTexture.NO_OVERLAY, model);
            buffers.endBatch();
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        RenderTarget mainTarget = mc.getMainRenderTarget();
        boolean captured = false;
        try {
            if (customItemTarget == null) {
                customItemTarget = new TextureTarget(CUSTOM_RT_SIZE, CUSTOM_RT_SIZE, true, Minecraft.ON_OSX);
                customItemTarget.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
            }
            customItemTarget.clear(Minecraft.ON_OSX);
            customItemTarget.bindWrite(true);

            // Render custom item ONCE into transparent offscreen target with clean ortho framing.
            PoseStack capturePose = new PoseStack();
            capturePose.translate(0.0, 0.0, -1.5);
            Matrix4f savedProj = new Matrix4f(RenderSystem.getProjectionMatrix());
            RenderSystem.setProjectionMatrix(new Matrix4f().ortho(-0.65F, 0.65F, -0.65F, 0.65F, 0.1F, 5.0F),
                    com.mojang.blaze3d.vertex.VertexSorting.ORTHOGRAPHIC_Z);
            try {
                itemRenderer.render(stack, ItemDisplayContext.FIXED, false, capturePose, buffers,
                        LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, model);
                buffers.endBatch();
                captured = true;
            } finally {
                RenderSystem.setProjectionMatrix(savedProj, com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN);
            }
        } catch (RuntimeException e) {
            ImmersiveEnchantment.LOGGER.debug("Custom item silhouette capture fell back to direct render: {}", e.toString());
            captured = false;
        } finally {
            mainTarget.bindWrite(true);
            RenderSystem.enableDepthTest();
            RenderSystem.defaultBlendFunc();
        }

        if (!captured || customItemTarget == null) {
            itemRenderer.render(stack, ItemDisplayContext.FIXED, false, pose, buffers, packedLight, OverlayTexture.NO_OVERLAY, model);
            buffers.endBatch();
            return;
        }

        // Composite captured item color once, then tint its exact alpha silhouette without re-invoking BEWLR.
        Matrix4f mat = pose.last().pose();
        float h = 0.65F;
        VertexConsumer baseVc = buffers.getBuffer(TableRenderTypes.offscreenBase(customItemTarget.getColorTextureId()));
        baseVc.vertex(mat, -h, -h, 0.0F).color(1F, 1F, 1F, 1F).uv(0F, 0F).endVertex();
        baseVc.vertex(mat, h, -h, 0.0F).color(1F, 1F, 1F, 1F).uv(1F, 0F).endVertex();
        baseVc.vertex(mat, h, h, 0.0F).color(1F, 1F, 1F, 1F).uv(1F, 1F).endVertex();
        baseVc.vertex(mat, -h, h, 0.0F).color(1F, 1F, 1F, 1F).uv(0F, 1F).endVertex();
        buffers.endBatch(TableRenderTypes.offscreenBase(customItemTarget.getColorTextureId()));

        VertexConsumer compVc = buffers.getBuffer(TableRenderTypes.offscreenComposite(customItemTarget.getColorTextureId()));
        ReactionState.Sample leftS = STATE.sample(-0.6, 0.0, ritualNowMs, wallNowMs, intensityMult, reducedFlash, laneRgb);
        ReactionState.Sample rightS = STATE.sample(0.6, 0.0, ritualNowMs, wallNowMs, intensityMult, reducedFlash, laneRgb);
        compVc.vertex(mat, -h, -h, 0.01F).color(leftS.r(), leftS.g(), leftS.b(), leftS.alpha()).uv(0F, 0F).endVertex();
        compVc.vertex(mat, h, -h, 0.01F).color(rightS.r(), rightS.g(), rightS.b(), rightS.alpha()).uv(1F, 0F).endVertex();
        compVc.vertex(mat, h, h, 0.01F).color(rightS.r(), rightS.g(), rightS.b(), rightS.alpha()).uv(1F, 1F).endVertex();
        compVc.vertex(mat, -h, h, 0.01F).color(leftS.r(), leftS.g(), leftS.b(), leftS.alpha()).uv(0F, 1F).endVertex();
        buffers.endBatch(TableRenderTypes.offscreenComposite(customItemTarget.getColorTextureId()));
    }

    private ItemReactionRenderer() {}
}
