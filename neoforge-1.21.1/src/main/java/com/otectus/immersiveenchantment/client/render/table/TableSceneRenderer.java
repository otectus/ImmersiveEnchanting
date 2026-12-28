package com.otectus.immersiveenchantment.client.render.table;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import com.otectus.immersiveenchantment.client.ClientRitual;
import com.otectus.immersiveenchantment.client.render.Palette;
import com.otectus.immersiveenchantment.client.table.ObservedTables;
import com.otectus.immersiveenchantment.client.table.TableCamera;
import com.otectus.immersiveenchantment.client.table.TableFocus;
import com.otectus.immersiveenchantment.client.table.TableFocus.GestureAnim;
import com.otectus.immersiveenchantment.client.table.TableFocus.PickPart;
import com.otectus.immersiveenchantment.client.table.TableFocus.Stage;
import com.otectus.immersiveenchantment.client.table.TableProjector;
import com.otectus.immersiveenchantment.config.ClientConfig;
import com.otectus.immersiveenchantment.network.TableDisplaySyncS2C.PublicPhase;
import com.otectus.immersiveenchantment.network.TablePageUpdateS2C;
import com.otectus.immersiveenchantment.table.TableFrame;
import com.otectus.immersiveenchantment.table.TableGeometry;
import com.otectus.immersiveenchantment.table.TableGeometry.Pt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import javax.annotation.Nullable;

/**
 * Renders the Living Grimoire physical enchanting table in world space:
 * <ul>
 *   <li>Thin fitted table rim, near cradle, 3 right-shoulder fuel sockets and edge resonance inlays.</li>
 *   <li>Articulated floating grimoire with covers, spine, turning pages, 3 embossed bookmarks, taut ribbon,
 *       relief seal and resolution receipt.</li>
 *   <li>Physical item and glint. The operator's chart is composed later by TableHudOverlay.</li>
 *   <li>Sanitized public observer scenes (book, item, calm ambient magic and coarse finish only).</li>
 * </ul>
 */
public final class TableSceneRenderer {
    private static final float PX = 1.0F / 16.0F;
    private static final int FULL_BRIGHT = LightTexture.FULL_BRIGHT;
    private static final int GOLD_INK = 0xE6C982;
    /** Smoothly blended pose weight: 0 = working view, 1 = overhead playing view. */
    private static float playBlend;
    private static float bookOpenBlend;
    private static long lastFrameNanos;
    private static boolean rendererReady;
    @Nullable private static ModelPart cachedArmWide;
    @Nullable private static ModelPart cachedArmSlim;

    /** Called by BlockEntityRenderDispatcherMixin to avoid drawing a duplicate floating book or Easy Magic items. */
    public static boolean suppressesVanillaBookAt(BlockPos pos) {
        if (!rendererReady) return false;
        if (TableFocus.isOwned() && !TableFocus.emergencyLinearFallback() && TableFocus.frame() != null && TableFocus.frame().pos().equals(pos)) {
            return true;
        }
        return ObservedTables.hasAt(pos);
    }

    /** Suppresses vanilla bookshelf glyph clutter from crossing active tracks during play. */
    public static boolean suppressesShelfParticlesAt(BlockPos pos) {
        return TableFocus.isOwned()
                && TableFocus.frame() != null && TableFocus.frame().pos().equals(pos);
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        RenderLevelStageEvent.Stage stage = event.getStage();
        if (stage == RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS) {
            long frameId = TableFocus.renderFrameId();
            TableProjector.capture(event, frameId);
            rendererReady = true;
            if (TableFocus.isOwned() && !TableFocus.emergencyLinearFallback() && !TableCamera.verifyRenderedCamera(event.getCamera().getPosition())) {
                String reason = TableCamera.lastFallbackReason();
                TableFocus.fallbackMidSong(reason != null ? reason : "camera_lost");
            }
            return;
        }
        if (stage != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        long nowNanos = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016F : Math.min(0.1F, (nowNanos - lastFrameNanos) / 1e9F);
        lastFrameNanos = nowNanos;
        updateBlends(dt);

        PoseStack pose = event.getPoseStack();
        PoseStack.Pose callerPose = pose.last();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Vec3 cam = event.getCamera().getPosition();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);

        try {
            // 1. Subdued approach highlight on targeted table in ordinary play (no camera pull).
            if (TableFocus.stage() == Stage.ORDINARY) {
                TableFocus.ApproachHighlight hi = TableFocus.approachHighlight();
                if (hi != null && mc.player != null) {
                    var approach = TableFrame.resolveApproach(hi.pos(), mc.player.position(), mc.player.getLookAngle());
                    renderApproachHighlight(pose, buffers, cam, TableFrame.standard(hi.pos(), approach), hi.fuel());
                }
            }

            // 2. Private operator scene (always takes priority over any public display at the same position).
            BlockPos privatePos = null;
            if (TableFocus.isOwned() && !TableFocus.emergencyLinearFallback() && TableFocus.frame() != null) {
                privatePos = TableFocus.frame().pos();
                renderOperatorTable(pose, buffers, cam, TableFocus.frame(), partialTick);
            }

            // 3. Sanitized nearby observer scenes.
            for (ObservedTables.Entry obs : ObservedTables.all()) {
                if (obs.frame.pos().equals(privatePos)) continue;
                if (obs.frame.origin().distanceToSqr(cam) > 48.0 * 48.0) continue;
                renderObservedTable(pose, buffers, cam, obs);
            }

            buffers.endBatch();
        } catch (RuntimeException | LinkageError e) {
            ImmersiveEnchantment.LOGGER.error("Living Grimoire render failed; falling back to screen mode", e);
            if (TableFocus.isOwned()) TableFocus.fallbackMidSong("render_exception");
        } finally {
            while (pose.last() != callerPose && !pose.clear()) pose.popPose();
        }
    }

    private static void updateBlends(float dt) {
        boolean reduced = ClientConfig.get(ClientConfig.REDUCED_MOTION);
        float targetPlay = TableFocus.isShowingPlayScene() ? 1.0F : 0.0F;
        float targetOpen = TableFocus.isOwned() ? 1 : 0;
        if (reduced) {
            playBlend = targetPlay;
            bookOpenBlend = targetOpen;
        } else {
            float speed = Math.min(1.0F, dt * 10.0F);
            playBlend += (targetPlay - playBlend) * speed;
            bookOpenBlend = Math.min(targetOpen, bookOpenBlend + dt * 5.0F);
            if (Math.abs(targetPlay - playBlend) < 0.02F) playBlend = targetPlay;
        }
    }

    // ---- operator private table scene ----------------------------------------------------------------------------

    private static void renderOperatorTable(PoseStack pose, MultiBufferSource.BufferSource buffers, Vec3 cam,
                                            TableFrame frame, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        int blockLight = LevelRenderer.getLightColor(mc.level, frame.pos().above());
        long wallNow = System.currentTimeMillis();
        ClientRitual ritual = TableFocus.activeRitual();
        long ritualNow = ritual != null ? ritual.nowMs() : 0L;
        Palette.Theme theme = Palette.theme(ritual != null ? ritual.theme : null);

        ItemReactionRenderer.syncFromFocus(ritual, TableFocus.finishResult(), TableFocus.finishAnimStartMs(), theme.primary());

        pose.pushPose();
        enterTableLocal(pose, frame, cam);

        // A. Decorative upgraded shell (rim, cradle recess, pale-gold cuts, 3 socket outlines).
        if (ClientConfig.get(ClientConfig.SHOW_DECORATIVE_SHELL)) {
            renderTableShell(pose, buffers, blockLight, ritual, theme, wallNow);
        }

        // B. Fuel sockets (recessed/dimmed during play, solid real fuel crystal appearance when seated).
        ItemStack fuel = TableFocus.fuelStack();
        boolean highlightSockets = !TableFocus.isShowingPlayScene()
                && (TableFocus.hoveredPart() == PickPart.SOCKETS || TableFocus.keyboardFocus() == PickPart.SOCKETS);
        renderFuelSockets(pose, buffers, fuel, blockLight, highlightSockets, playBlend);

        // C. Optional adapter extra action emblem (Easy Magic reroll) on left shoulder during setup.
        TablePageUpdateS2C page = TableFocus.page();
        if (!TableFocus.isShowingPlayScene() && page != null && !page.extraActions().isEmpty()) {
            boolean hiExtra = TableFocus.hoveredPart() == PickPart.EXTRA_ACTION || TableFocus.keyboardFocus() == PickPart.EXTRA_ACTION;
            renderExtraActionEmblem(pose, buffers, page.extraActions().get(0).enabled(), hiExtra, wallNow);
        }

        // D. Target item on the near cradle (with contact shadow, gesture travel and ItemReactionRenderer!).
        ItemStack target = TableFocus.targetStack();
        Pt itemPt = TableGeometry.TARGET_WORK_CENTER.lerp(TableGeometry.TARGET_PLAY_CENTER, playBlend);
        boolean hiCradle = !TableFocus.isShowingPlayScene()
                && (target.isEmpty() || TableFocus.hoveredPart() == PickPart.CRADLE || TableFocus.keyboardFocus() == PickPart.CRADLE);
        renderCradleShadowAndOutline(pose, buffers, itemPt, !target.isEmpty(), hiCradle, !fuel.isEmpty() && target.isEmpty());

        if (!target.isEmpty()) {
            pose.pushPose();
            double gx = 0, gh = 0, gz = 0;
            GestureAnim g = TableFocus.activeGesture();
            if (g != null && !ClientConfig.get(ClientConfig.REDUCED_MOTION)) {
                float p = (float) TableGeometry.smootherstep(g.progress(wallNow));
                if (g.kind() == TableFocus.GestureKind.PLACE_TARGET) {
                    gh = (1.0F - p) * 2.4;
                    gz = (1.0F - p) * 2.2;
                } else if (g.kind() == TableFocus.GestureKind.TAKE_TARGET) {
                    gh = p * 2.2;
                    gz = p * 2.6;
                }
            }
            pose.translate((itemPt.x() + gx) * PX, (itemPt.h() + gh) * PX, (itemPt.z() + gz) * PX);
            ItemReactionRenderer.renderTargetItem(pose, buffers, target, blockLight,
                    playBlend > 0.5F, ritualNow, wallNow, true);
            pose.popPose();
        }

        // Optional brief translucent first-person placement sleeve during setup gestures ONLY (cleared before count-in).
        GestureAnim gesture = TableFocus.activeGesture();
        if (!TableFocus.isShowingPlayScene() && gesture != null
                && ClientConfig.get(ClientConfig.SHOW_FIRST_PERSON_HAND)
                && !ClientConfig.get(ClientConfig.REDUCED_MOTION)) {
            renderPlacementSleeve(pose, buffers, gesture, blockLight, wallNow);
        }

        // E. Articulated Living Grimoire (open pages with bookmarks + seal in setup; folded back in play; receipt on result).
        renderLivingGrimoire(pose, buffers);

        // G. Subtle ambient glyphs skimming toward the book between phrases (never entering playable tracks).
        if (!TableFocus.isShowingPlayScene() && !ClientConfig.get(ClientConfig.REDUCED_MOTION)) {
            renderAmbientBookMotes(pose, buffers, theme, wallNow);
        }

        pose.popPose();
    }

    // ---- table shell & resonance rim -----------------------------------------------------------------------------

    private static void renderTableShell(PoseStack pose, MultiBufferSource.BufferSource buffers, int light,
                                         @Nullable ClientRitual ritual, Palette.Theme theme, long wallNow) {
        PoseStack.Pose lastPose = pose.last();
        Matrix4f mat = lastPose.pose();
        // Top textured overlay quad covering the obsidian slab (16x16 model px at h = 0.04 px).
        VertexConsumer tex = buffers.getBuffer(RenderType.entityTranslucent(TableRenderTypes.TABLE_OVERLAY_TEX));
        float y = 0.04F * PX;
        float half = 7.95F * PX;
        tex.addVertex(mat, -half, y, -half).setColor(255, 255, 255, 235).setUv(0F, 0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(lastPose, 0, 1, 0);
        tex.addVertex(mat, -half, y, half).setColor(255, 255, 255, 235).setUv(0F, 1F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(lastPose, 0, 1, 0);
        tex.addVertex(mat, half, y, half).setColor(255, 255, 255, 235).setUv(1F, 1F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(lastPose, 0, 1, 0);
        tex.addVertex(mat, half, y, -half).setColor(255, 255, 255, 235).setUv(1F, 0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(lastPose, 0, 1, 0);
        buffers.endBatch(RenderType.entityTranslucent(TableRenderTypes.TABLE_OVERLAY_TEX));

        // Tidy sequence of rim resonance segments along left and right edges (cosmetic only, center stays clean).
        VertexConsumer glow = buffers.getBuffer(TableRenderTypes.WORLD_GLOW);
        double resonance = ritual != null ? ritual.resonance : 0.35;
        int segments = 8;
        int lit = (int) Math.round(resonance * segments);
        boolean missFlicker = ritual != null && ritual.nowMs() - ritual.lastMissAtMs < 240L;
        for (int side = -1; side <= 1; side += 2) {
            float sx = side * 7.35F;
            for (int i = 0; i < segments; i++) {
                float sz = 5.4F - i * 1.45F;
                boolean active = i < lit;
                int rgb = active ? theme.primary() : (missFlicker && i == lit ? ItemReactionRenderer.MISS_RED_RGB : 0x4A3D35);
                float alpha = active ? (0.45F - 0.22F * playBlend) : 0.24F;
                quadFlat(glow, mat, sx - 0.16F, sx + 0.16F, 0.12F, sz - 0.45F, sz + 0.45F, rgb, alpha);
            }
        }
        buffers.endBatch(TableRenderTypes.WORLD_GLOW);
    }

    private static void renderCradleShadowAndOutline(PoseStack pose, MultiBufferSource.BufferSource buffers,
                                                     Pt itemPt, boolean hasItem, boolean highlighted, boolean fuelOnlyCue) {
        Matrix4f mat = pose.last().pose();
        VertexConsumer glow = buffers.getBuffer(TableRenderTypes.WORLD_GLOW);
        // Dark shallow rest shadow so even bright items read cleanly in daylight.
        quadFlat(glow, mat, -4.3F, 4.3F, 0.08F, (float) itemPt.z() - 1.85F, (float) itemPt.z() + 1.85F,
                0x0A080C, hasItem ? 0.56F : 0.32F);
        if (highlighted || fuelOnlyCue || !hasItem) {
            int col = highlighted ? GOLD_INK : 0x6AA8E8;
            float a = highlighted ? 0.85F : 0.42F;
            float z0 = (float) itemPt.z() - 1.95F, z1 = (float) itemPt.z() + 1.95F;
            outlineRectFlat(glow, mat, -4.4F, 4.4F, 0.15F, z0, z1, 0.18F, col, a);
        }
        buffers.endBatch(TableRenderTypes.WORLD_GLOW);
    }

    private static void renderFuelSockets(PoseStack pose, MultiBufferSource.BufferSource buffers, ItemStack fuel,
                                          int light, boolean highlighted, float dimPlay) {
        Matrix4f mat = pose.last().pose();
        VertexConsumer glow = buffers.getBuffer(TableRenderTypes.WORLD_GLOW);
        int filled = Math.min(3, fuel.getCount());
        float visAlpha = 1.0F - dimPlay * 0.65F;
        for (int i = 0; i < TableGeometry.FUEL_SOCKETS.length; i++) {
            Pt s = TableGeometry.FUEL_SOCKETS[i];
            boolean isLit = i < filled;
            float r = 0.68F;
            // Recessed dark well
            quadFlat(glow, mat, (float) s.x() - r, (float) s.x() + r, 0.10F, (float) s.z() - r, (float) s.z() + r,
                    0x10131C, 0.72F * visAlpha);
            int rimCol = isLit ? 0x3D82F6 : (highlighted ? GOLD_INK : 0x6B6258);
            outlineRectFlat(glow, mat, (float) s.x() - r - 0.12F, (float) s.x() + r + 0.12F, 0.14F,
                    (float) s.z() - r - 0.12F, (float) s.z() + r + 0.12F, 0.13F, rimCol, (isLit ? 0.9F : 0.55F) * visAlpha);
            if (isLit) {
                // Reflected sapphire sheen on the adjacent stone bevel.
                quadFlat(glow, mat, (float) s.x() - 0.48F, (float) s.x() + 0.48F, 0.16F,
                        (float) s.z() - 0.48F, (float) s.z() + 0.48F, 0x4E94FF, 0.55F * visAlpha);
            }
        }
        buffers.endBatch(TableRenderTypes.WORLD_GLOW);

        // Render the actual fuel item (lapis or modded enchanting fuel) seated in each filled socket.
        if (filled > 0 && !fuel.isEmpty() && dimPlay < 0.85F) {
            Minecraft mc = Minecraft.getInstance();
            ItemStack singleFuel = fuel.copyWithCount(1);
            for (int i = 0; i < filled; i++) {
                Pt s = TableGeometry.FUEL_SOCKETS[i];
                pose.pushPose();
                pose.translate(s.x() * PX, (s.h() + 0.18 - dimPlay * 0.25) * PX, s.z() * PX);
                pose.mulPose(Axis.XP.rotationDegrees(-90.0F));
                pose.mulPose(Axis.ZP.rotationDegrees(i * 22.0F - 18.0F));
                float sc = 0.145F * (1.0F - dimPlay * 0.35F);
                pose.scale(sc, sc, sc);
                mc.getItemRenderer().renderStatic(singleFuel, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, pose, buffers, mc.level, i);
                pose.popPose();
            }
            buffers.endBatch();
        }
    }

    private static void renderExtraActionEmblem(PoseStack pose, MultiBufferSource.BufferSource buffers,
                                                boolean enabled, boolean highlighted, long wallNow) {
        Matrix4f mat = pose.last().pose();
        VertexConsumer glow = buffers.getBuffer(TableRenderTypes.WORLD_GLOW);
        Pt p = TableGeometry.EXTRA_ACTION_CENTER;
        int col = !enabled ? 0x55525A : (highlighted ? 0xFFE38F : 0x5EC9B8);
        quadFlat(glow, mat, (float) p.x() - 1.15F, (float) p.x() + 1.15F, 0.12F,
                (float) p.z() - 1.15F, (float) p.z() + 1.15F, 0x16141D, 0.78F);
        outlineRectFlat(glow, mat, (float) p.x() - 1.25F, (float) p.x() + 1.25F, 0.16F,
                (float) p.z() - 1.25F, (float) p.z() + 1.25F, 0.16F, col, highlighted ? 0.95F : 0.72F);
        // Subtle diamond sigil inside the reroll medallion.
        quadFlat(glow, mat, (float) p.x() - 0.45F, (float) p.x() + 0.45F, 0.18F,
                (float) p.z() - 0.45F, (float) p.z() + 0.45F, col, enabled ? 0.65F : 0.25F);
        buffers.endBatch(TableRenderTypes.WORLD_GLOW);
    }

    // ---- articulated living grimoire -----------------------------------------------------------------------------

    static Pt bookCenter() {
        return TableGeometry.BOOK_WORK_CENTER.lerp(TableGeometry.BOOK_PLAY_CENTER, playBlend);
    }

    static float bookTiltDegrees() {
        return 36.0F - playBlend * 16.0F;
    }

    private static void renderLivingGrimoire(PoseStack pose, MultiBufferSource.BufferSource buffers) {
        Pt bookCenter = bookCenter();
        float tiltDeg = bookTiltDegrees();
        float pageSpread = 0.25F + 0.75F * bookOpenBlend;
        pose.pushPose();
        pose.translate(bookCenter.x() * PX, bookCenter.h() * PX, bookCenter.z() * PX);
        // Right-hand -X rotation tilts page normal (0,0,+1) up & toward player (+y, +z) and pageUp (0,+1,0) to (+y, -z).
        pose.mulPose(Axis.XP.rotationDegrees(tiltDeg - 90.0F));

        PoseStack.Pose lastPose = pose.last();
        Matrix4f mat = lastPose.pose();
        float halfW = (float) BookPageLayout.HALF_WIDTH * pageSpread;
        float halfH = (float) BookPageLayout.HALF_HEIGHT;

        // Articulated leather covers & gold spine.
        VertexConsumer solid = buffers.getBuffer(TableRenderTypes.WORLD_SOLID_COLOR);
        quadZ(solid, mat, -halfW - 0.45F, halfW + 0.45F, -halfH - 0.35F, halfH + 0.35F, -0.32F, 0x4E1B22, 1.0F);
        // Gold spine & corner clasps.
        quadZ(solid, mat, -0.32F, 0.32F, -halfH - 0.40F, halfH + 0.40F, -0.20F, 0xC99E44, 1.0F);
        // Thick stacked page blocks beneath the active open leaf.
        quadZ(solid, mat, -halfW - 0.12F, -0.18F, -halfH - 0.08F, halfH + 0.08F, -0.14F, 0xCBB78E, 1.0F);
        quadZ(solid, mat, 0.18F, halfW + 0.12F, -halfH - 0.08F, halfH + 0.08F, -0.14F, 0xCBB78E, 1.0F);
        buffers.endBatch(TableRenderTypes.WORLD_SOLID_COLOR);

        // Textured parchment pages (grimoire_pages.png).
        VertexConsumer pagesTex = buffers.getBuffer(RenderType.entityCutoutNoCull(TableRenderTypes.GRIMOIRE_PAGES_TEX));
        float zPage = 0.0F;
        pagesTex.addVertex(mat, -halfW * PX, halfH * PX, zPage).setColor(255, 255, 255, 255).setUv(0F, 0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(lastPose, 0, 0, 1);
        pagesTex.addVertex(mat, -halfW * PX, -halfH * PX, zPage).setColor(255, 255, 255, 255).setUv(0F, 1F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(lastPose, 0, 0, 1);
        pagesTex.addVertex(mat, halfW * PX, -halfH * PX, zPage).setColor(255, 255, 255, 255).setUv(1F, 1F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(lastPose, 0, 0, 1);
        pagesTex.addVertex(mat, halfW * PX, halfH * PX, zPage).setColor(255, 255, 255, 255).setUv(1F, 0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(lastPose, 0, 0, 1);
        buffers.endBatch(RenderType.entityCutoutNoCull(TableRenderTypes.GRIMOIRE_PAGES_TEX));

        // Spine seam & subtle theme border tint.
        VertexConsumer glow = buffers.getBuffer(TableRenderTypes.WORLD_GLOW);
        quadZ(glow, mat, -0.16F, 0.16F, -halfH, halfH, 0.04F, 0x3D2B1D, 0.48F);

        buffers.endBatch(TableRenderTypes.WORLD_GLOW);
        pose.popPose();
    }

    public static boolean pagesReady() {
        return bookOpenBlend >= 0.99F && playBlend <= 0.02F;
    }

    public static void resetBook() {
        bookOpenBlend = 0;
        playBlend = 0;
    }

    // ---- public observer scene (strictly sanitized!) -------------------------------------------------------------

    private static void renderObservedTable(PoseStack pose, MultiBufferSource.BufferSource buffers, Vec3 cam,
                                            ObservedTables.Entry obs) {
        Minecraft mc = Minecraft.getInstance();
        int light = LevelRenderer.getLightColor(mc.level, obs.frame.pos().above());
        long wallNow = System.currentTimeMillis();

        pose.pushPose();
        enterTableLocal(pose, obs.frame, cam);

        // 1. Subtle table rim shell (no socket counts or private highlights!).
        if (ClientConfig.get(ClientConfig.SHOW_DECORATIVE_SHELL)) {
            PoseStack.Pose lastPose = pose.last();
            Matrix4f mat = lastPose.pose();
            VertexConsumer tex = buffers.getBuffer(RenderType.entityTranslucent(TableRenderTypes.TABLE_OVERLAY_TEX));
            float y = 0.04F * PX, half = 7.95F * PX;
            tex.addVertex(mat, -half, y, -half).setColor(255, 255, 255, 210).setUv(0F, 0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(lastPose, 0, 1, 0);
            tex.addVertex(mat, -half, y, half).setColor(255, 255, 255, 210).setUv(0F, 1F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(lastPose, 0, 1, 0);
            tex.addVertex(mat, half, y, half).setColor(255, 255, 255, 210).setUv(1F, 1F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(lastPose, 0, 1, 0);
            tex.addVertex(mat, half, y, -half).setColor(255, 255, 255, 210).setUv(1F, 0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(lastPose, 0, 1, 0);
            buffers.endBatch(RenderType.entityTranslucent(TableRenderTypes.TABLE_OVERLAY_TEX));
        }

        // 2. Sanitized item resting on the cradle (with coarse applied/unbound finish sweep ONLY).
        if (!obs.item.isEmpty()) {
            pose.pushPose();
            Pt pt = TableGeometry.TARGET_WORK_CENTER;
            pose.translate(pt.x() * PX, pt.h() * PX, pt.z() * PX);
            BakedModel model = mc.getItemRenderer().getModel(obs.item, mc.level, null, 0);
            ItemReactionRenderer.applyShapeAwarePose(pose, obs.item, model, false);
            mc.getItemRenderer().render(obs.item, ItemDisplayContext.FIXED, false, pose, buffers, light, OverlayTexture.NO_OVERLAY, model);
            buffers.endBatch();
            pose.popPose();
        }

        // 3. Articulated book with blank decorative parchment (never real offer text!).
        boolean binding = obs.phase == PublicPhase.BINDING;
        Pt bookPt = binding ? TableGeometry.BOOK_PLAY_CENTER : TableGeometry.BOOK_WORK_CENTER;
        float bob = ClientConfig.get(ClientConfig.REDUCED_MOTION) ? 0.0F : (float) Math.sin(wallNow / 700.0) * 0.14F;
        pose.pushPose();
        pose.translate(bookPt.x() * PX, (bookPt.h() + bob) * PX, bookPt.z() * PX);
        pose.mulPose(Axis.XP.rotationDegrees(binding ? -70.0F : -54.0F));
        PoseStack.Pose bPose = pose.last();
        Matrix4f bMat = bPose.pose();
        float halfW = 4.8F, halfH = 3.0F;
        VertexConsumer solid = buffers.getBuffer(TableRenderTypes.WORLD_SOLID_COLOR);
        quadZ(solid, bMat, -halfW - 0.4F, halfW + 0.4F, -halfH - 0.3F, halfH + 0.3F, -0.30F, 0x4E1B22, 1.0F);
        quadZ(solid, bMat, -0.30F, 0.30F, -halfH - 0.35F, halfH + 0.35F, -0.18F, 0xC99E44, 1.0F);
        buffers.endBatch(TableRenderTypes.WORLD_SOLID_COLOR);
        VertexConsumer pagesTex = buffers.getBuffer(RenderType.entityCutoutNoCull(TableRenderTypes.GRIMOIRE_PAGES_TEX));
        pagesTex.addVertex(bMat, -halfW * PX, halfH * PX, 0F).setColor(255, 255, 255, 255).setUv(0F, 0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(bPose, 0, 0, 1);
        pagesTex.addVertex(bMat, -halfW * PX, -halfH * PX, 0F).setColor(255, 255, 255, 255).setUv(0F, 1F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(bPose, 0, 0, 1);
        pagesTex.addVertex(bMat, halfW * PX, -halfH * PX, 0F).setColor(255, 255, 255, 255).setUv(1F, 1F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(bPose, 0, 0, 1);
        pagesTex.addVertex(bMat, halfW * PX, halfH * PX, 0F).setColor(255, 255, 255, 255).setUv(1F, 0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(bPose, 0, 0, 1);
        buffers.endBatch(RenderType.entityCutoutNoCull(TableRenderTypes.GRIMOIRE_PAGES_TEX));
        pose.popPose();

        // 4. Neutral arcane ambient motes while binding + coarse final light (applied vs unbound).
        if (!ClientConfig.get(ClientConfig.REDUCED_MOTION)) {
            if (binding) {
                renderAmbientBookMotes(pose, buffers, Palette.ARCANE, wallNow);
            }
            float fp = obs.finishProgress(wallNow);
            if (fp >= 0.0F && fp < 1.0F) {
                Matrix4f mat = pose.last().pose();
                VertexConsumer glow = buffers.getBuffer(TableRenderTypes.WORLD_GLOW);
                float alpha = (float) Math.sin(Math.PI * fp) * (obs.finishApplied ? 0.65F : 0.35F);
                int col = obs.finishApplied ? Palette.ARCANE.glyph() : 0x7A7480;
                float r = 2.0F + fp * 2.5F;
                Pt t = TableGeometry.TARGET_WORK_CENTER;
                outlineRectFlat(glow, mat, (float) t.x() - r, (float) t.x() + r, (float) t.h() + 0.3F,
                        (float) t.z() - r * 0.6F, (float) t.z() + r * 0.6F, 0.25F, col, alpha);
                buffers.endBatch(TableRenderTypes.WORLD_GLOW);
            }
        }

        pose.popPose();
    }

    private static void renderApproachHighlight(PoseStack pose, MultiBufferSource.BufferSource buffers, Vec3 cam,
                                                TableFrame frame, boolean fuel) {
        pose.pushPose();
        enterTableLocal(pose, frame, cam);
        Matrix4f mat = pose.last().pose();
        VertexConsumer glow = buffers.getBuffer(TableRenderTypes.WORLD_GLOW);
        if (fuel) {
            for (Pt s : TableGeometry.FUEL_SOCKETS) {
                outlineRectFlat(glow, mat, (float) s.x() - 0.72F, (float) s.x() + 0.72F, 0.12F,
                        (float) s.z() - 0.72F, (float) s.z() + 0.72F, 0.12F, 0x5EA8FF, 0.55F);
            }
        } else {
            Pt c = TableGeometry.TARGET_WORK_CENTER;
            outlineRectFlat(glow, mat, -4.3F, 4.3F, 0.12F, (float) c.z() - 1.9F, (float) c.z() + 1.9F, 0.14F, GOLD_INK, 0.48F);
        }
        buffers.endBatch(TableRenderTypes.WORLD_GLOW);
        pose.popPose();
    }

    private static void renderAmbientBookMotes(PoseStack pose, MultiBufferSource.BufferSource buffers,
                                               Palette.Theme theme, long wallNow) {
        Matrix4f mat = pose.last().pose();
        VertexConsumer glow = buffers.getBuffer(TableRenderTypes.WORLD_GLOW);
        for (int i = 0; i < 6; i++) {
            double phase = ((wallNow / 2400.0) + i / 6.0) % 1.0;
            double angle = i * 1.047 + wallNow / 1800.0;
            double rad = 6.2 * (1.0 - phase * 0.65);
            float mx = (float) ((i % 2 == 0 ? -1 : 1) * (5.8 + Math.cos(angle) * 0.42));
            float mz = (float) (-3.0 + Math.sin(angle) * rad * 0.55);
            float mh = (float) (4.5 + Math.sin(phase * Math.PI) * 2.2);
            float a = (float) Math.sin(phase * Math.PI) * 0.45F;
            quadFlat(glow, mat, mx - 0.18F, mx + 0.18F, mh, mz - 0.18F, mz + 0.18F, theme.glyph(), a);
        }
        buffers.endBatch(TableRenderTypes.WORLD_GLOW);
    }

    /** Optional short translucent sleeve matching skin & dominant hand during setup placement/retrieval only. */
    private static void renderPlacementSleeve(PoseStack pose, MultiBufferSource.BufferSource buffers,
                                              GestureAnim gesture, int light, long wallNow) {
        Minecraft mc = Minecraft.getInstance();
        AbstractClientPlayer player = mc.player;
        if (player == null) return;
        float p = (float) TableGeometry.smootherstep(gesture.progress(wallNow));
        float arc = (float) Math.sin(Math.PI * p);
        if (arc <= 0.05F) return;

        boolean rightHanded = player.getMainArm() == HumanoidArm.RIGHT;
        PlayerSkin skin = player.getSkin();
        boolean slim = skin.model() == PlayerSkin.Model.SLIM;
        ModelPart arm = resolveArmPart(mc, slim, rightHanded);
        if (arm == null) return;

        float sideSign = rightHanded ? 1.0F : -1.0F;
        Pt dst = (gesture.kind() == TableFocus.GestureKind.SEAT_FUEL || gesture.kind() == TableFocus.GestureKind.TAKE_FUEL)
                ? TableGeometry.SOCKET_GROUP_CENTER : TableGeometry.TARGET_WORK_CENTER;

        pose.pushPose();
        pose.translate((dst.x() + sideSign * (3.2F - 1.6F * arc)) * PX,
                (dst.h() + 2.6F - 1.2F * arc) * PX,
                (dst.z() + 5.5F - 2.6F * arc) * PX);
        pose.mulPose(Axis.XP.rotationDegrees(-62.0F));
        pose.mulPose(Axis.ZP.rotationDegrees(sideSign * 14.0F));
        pose.scale(0.65F, 0.65F, 0.65F);

        var savedPose = arm.storePose();
        try {
            arm.setPos(0F, 0F, 0F);
            arm.setRotation(0F, 0F, 0F);
            VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(skin.texture()));
            int color = FastColor.ARGB32.colorFromFloat(0.45F * arc, 1.0F, 1.0F, 1.0F);
            arm.render(pose, vc, light, OverlayTexture.NO_OVERLAY, color);
            buffers.endBatch(RenderType.entityTranslucent(skin.texture()));
        } finally {
            arm.loadPose(savedPose);
            pose.popPose();
        }
    }

    @Nullable
    private static ModelPart resolveArmPart(Minecraft mc, boolean slim, boolean right) {
        try {
            if (slim) {
                if (cachedArmSlim == null) {
                    PlayerModel<AbstractClientPlayer> pm = new PlayerModel<>(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM), true);
                    cachedArmSlim = right ? pm.rightArm : pm.leftArm;
                }
                return cachedArmSlim;
            } else {
                if (cachedArmWide == null) {
                    PlayerModel<AbstractClientPlayer> pm = new PlayerModel<>(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER), false);
                    cachedArmWide = right ? pm.rightArm : pm.leftArm;
                }
                return cachedArmWide;
            }
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static void quadFlat(VertexConsumer vc, Matrix4f mat, float x0, float x1, float h, float z0, float z1, int rgb, float alpha) {
        int cr = (rgb >> 16) & 0xFF, cg = (rgb >> 8) & 0xFF, cb = rgb & 0xFF, ca = Math.round(Math.max(0F, Math.min(1F, alpha)) * 255);
        vc.addVertex(mat, x0 * PX, h * PX, z0 * PX).setColor(cr, cg, cb, ca);
        vc.addVertex(mat, x0 * PX, h * PX, z1 * PX).setColor(cr, cg, cb, ca);
        vc.addVertex(mat, x1 * PX, h * PX, z1 * PX).setColor(cr, cg, cb, ca);
        vc.addVertex(mat, x1 * PX, h * PX, z0 * PX).setColor(cr, cg, cb, ca);
    }

    private static void outlineRectFlat(VertexConsumer vc, Matrix4f mat, float x0, float x1, float h, float z0, float z1,
                                        float thickness, int rgb, float alpha) {
        quadFlat(vc, mat, x0, x1, h, z0, z0 + thickness, rgb, alpha);
        quadFlat(vc, mat, x0, x1, h, z1 - thickness, z1, rgb, alpha);
        quadFlat(vc, mat, x0, x0 + thickness, h, z0, z1, rgb, alpha);
        quadFlat(vc, mat, x1 - thickness, x1, h, z0, z1, rgb, alpha);
    }

    private static void quadZ(VertexConsumer vc, Matrix4f mat, float x0, float x1, float y0, float y1, float z, int rgb, float alpha) {
        int cr = (rgb >> 16) & 0xFF, cg = (rgb >> 8) & 0xFF, cb = rgb & 0xFF, ca = Math.round(Math.max(0F, Math.min(1F, alpha)) * 255);
        vc.addVertex(mat, x0 * PX, y0 * PX, z * PX).setColor(cr, cg, cb, ca);
        vc.addVertex(mat, x1 * PX, y0 * PX, z * PX).setColor(cr, cg, cb, ca);
        vc.addVertex(mat, x1 * PX, y1 * PX, z * PX).setColor(cr, cg, cb, ca);
        vc.addVertex(mat, x0 * PX, y1 * PX, z * PX).setColor(cr, cg, cb, ca);
    }

    private static void enterTableLocal(PoseStack pose, TableFrame frame, Vec3 cam) {
        Vec3 o = frame.origin();
        pose.translate(o.x - cam.x, o.y - cam.y, o.z - cam.z);
        pose.mulPose(Axis.YP.rotationDegrees(frame.frameYawDegrees()));
    }

    public static void onResourceReload() {
        cachedArmWide = null;
        cachedArmSlim = null;
        ItemReactionRenderer.disposeTargets();
    }

    private TableSceneRenderer() {}
}
