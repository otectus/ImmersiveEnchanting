package com.otectus.immersiveenchantment.client.table;

import com.otectus.immersiveenchantment.config.ClientConfig;
import com.otectus.immersiveenchantment.table.TableFrame;
import com.otectus.immersiveenchantment.table.TableGeometry;
import com.otectus.immersiveenchantment.table.TableGeometry.CameraRig;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * Collision-aware, zero-roll camera choreography for the Living Grimoire.
 *
 * <p>Lifecycle guarantees:
 * <ul>
 *   <li>Approach (360 ms): glides from live game camera to a three-quarter working pose.</li>
 *   <li>Working: completely still so interactive targets never drift under the cursor.</li>
 *   <li>Seal -> Play (540 ms): arcs overhead and finishes cleanly BEFORE the ritual request is sent.</li>
 *   <li>Count-in through Pending result: 100% frozen shot (no sway, bob, zoom, shake or chasing notes).</li>
 *   <li>Readback (420 ms): gently lowers back toward working view once authoritative result arrives.</li>
 *   <li>Exit (260 ms): blends smoothly back to the live ordinary camera; hard interrupts release instantly.</li>
 * </ul>
 */
public final class TableCamera {
    public record Pose(Vec3 pos, float yaw, float pitch, double fovDeg, boolean detached) {}

    public enum Mode { INACTIVE, APPROACH, WORKING, TO_PLAY, PLAYING_FROZEN, READBACK, EXITING }

    private static final double APPROACH_MS = 360.0;
    private static final double TO_PLAY_MS = 540.0;
    private static final double READBACK_MS = 420.0;
    private static final double EXIT_MS = 260.0;
    private static final double CLEARANCE_RADIUS = 0.14;

    private static Mode mode = Mode.INACTIVE;
    @Nullable private static TableFrame activeFrame;
    @Nullable private static CameraRig resolvedWorkRig;
    @Nullable private static CameraRig resolvedPlayRig;
    @Nullable private static Vec3 resolvedWorkEye, resolvedWorkAim;
    @Nullable private static Vec3 resolvedPlayEye, resolvedPlayAim;
    private static double resolvedWorkFov = 52.0;
    private static double resolvedPlayFov = 46.0;

    private static Vec3 fromPos = Vec3.ZERO, toPos = Vec3.ZERO;
    private static float fromYaw, fromPitch, toYaw, toPitch;
    private static double fromFov = 70.0, toFov = 52.0;
    private static double arcLift;
    private static long transitionStartNanos;
    private static double transitionDurationMs;
    private static boolean noCameraMove;

    /** Last live game camera state captured before our override (used for smooth start and exit). */
    private static Vec3 livePos = Vec3.ZERO;
    private static float liveYaw, livePitch;
    private static double liveFov = 70.0;
    private static boolean liveCaptured;

    /** Hook & external camera-mod verification. */
    private static int renderedFramesWithOverride;
    private static int cameraMixinFrames;
    private static int driftFrames;
    @Nullable private static Vec3 expectedAppliedPos;
    @Nullable private static String lastFallbackReason;

    public static Mode mode() {
        return mode;
    }

    public static boolean isOverriding() {
        return mode != Mode.INACTIVE && !noCameraMove;
    }

    /** True while camera has left the player's eyes (suppresses crosshair, view bob, and first-person hand). */
    public static boolean ownsCamera() {
        return mode != Mode.INACTIVE && !noCameraMove;
    }

    public static boolean isPlayingFrozen() {
        return mode == Mode.PLAYING_FROZEN;
    }

    public static boolean isPlayShotArrived() {
        if (noCameraMove) return mode == Mode.PLAYING_FROZEN || mode == Mode.TO_PLAY;
        if (mode == Mode.PLAYING_FROZEN) return true;
        if (mode != Mode.TO_PLAY) return false;
        return transitionProgress() >= 1.0;
    }

    @Nullable
    public static String activeRigId() {
        if (noCameraMove) return "no_camera";
        if (mode == Mode.TO_PLAY || mode == Mode.PLAYING_FROZEN) {
            return resolvedPlayRig != null ? resolvedPlayRig.id() : "none";
        }
        return resolvedWorkRig != null ? resolvedWorkRig.id() : "none";
    }

    @Nullable
    public static String lastFallbackReason() {
        return lastFallbackReason;
    }

    /**
     * Attempts to fit both a working shot and an overhead play shot for {@code frame}.
     * Returns true if a readable pose was verified; false if caller should fall back to compatible screen mode.
     */
    public static boolean begin(TableFrame frame, int expectedAnchors) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.getCameraEntity() != mc.player) {
            lastFallbackReason = "camera_entity_mismatch";
            return false;
        }
        activeFrame = frame;
        lastFallbackReason = null;
        renderedFramesWithOverride = 0;
        cameraMixinFrames = 0;
        driftFrames = 0;
        expectedAppliedPos = null;

        ClientConfig.CameraMode camMode = ClientConfig.cameraMode();
        if (camMode == ClientConfig.CameraMode.NO_CAMERA) {
            // Eye-level mode is allowed only if the player's eye has a clear view of the table's target & book.
            Vec3 eye = mc.player.getEyePosition();
            if (!isPointClearlyVisible(mc.level, frame.pos(), eye, frame.worldPoint(TableGeometry.TARGET_PLAY_CENTER))
                    || eye.distanceTo(frame.origin()) > 4.2) {
                lastFallbackReason = "eye_view_obstructed";
                return false;
            }
            noCameraMove = true;
            mode = Mode.WORKING;
            return true;
        }

        noCameraMove = false;
        double aspect = Math.max(0.5, (double) mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight()));
        double narrowBoost = aspect < 1.35 ? (1.35 - aspect) * 14.0 : 0.0;

        // Fit working rig.
        CameraRig bestWork = findClearRig(mc.level, frame, TableGeometry.WORK_CANDIDATES, aspect, narrowBoost, expectedAnchors, false);
        if (bestWork == null) {
            lastFallbackReason = "work_camera_obstructed";
            return false;
        }
        // Fit play rig upfront (or verify at least one readable play rig exists).
        CameraRig bestPlay = findClearRig(mc.level, frame, TableGeometry.PLAY_CANDIDATES, aspect, narrowBoost, expectedAnchors, true);
        if (bestPlay == null) {
            lastFallbackReason = "play_camera_obstructed";
            return false;
        }

        resolvedWorkRig = bestWork;
        resolvedWorkAim = frame.worldPoint(bestWork.aim());
        resolvedWorkEye = frame.worldPoint(bestWork.eye());
        resolvedWorkFov = Math.min(82.0, bestWork.verticalFovDeg() + narrowBoost);

        resolvedPlayRig = bestPlay;
        resolvedPlayAim = frame.worldPoint(bestPlay.aim());
        resolvedPlayEye = frame.worldPoint(bestPlay.eye());
        resolvedPlayFov = Math.min(82.0, bestPlay.verticalFovDeg() + narrowBoost);

        Vec3 startEye = liveCaptured ? livePos : mc.player.getEyePosition();
        float startY = liveCaptured ? liveYaw : mc.player.getYRot();
        float startP = liveCaptured ? livePitch : mc.player.getXRot();
        double startF = liveCaptured ? liveFov : mc.options.fov().get();

        float[] workAngles = lookAngles(resolvedWorkEye, resolvedWorkAim);
        boolean instant = camMode == ClientConfig.CameraMode.INSTANT || ClientConfig.get(ClientConfig.REDUCED_MOTION)
                || !isPathClear(mc.level, frame.pos(), startEye, resolvedWorkEye);
        startTransition(Mode.APPROACH, startEye, startY, startP, startF,
                resolvedWorkEye, workAngles[0], workAngles[1], resolvedWorkFov,
                instant ? 0.0 : APPROACH_MS, instant ? 0.0 : 0.05);
        return true;
    }

    /** Transitions smoothly from working shot to the overhead playing shot (before StartRitualC2S is sent). */
    public static boolean moveToPlay(int anchors) {
        if (activeFrame == null) return false;
        if (noCameraMove) {
            mode = Mode.PLAYING_FROZEN;
            return true;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return false;
        double aspect = Math.max(0.5, (double) mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight()));
        double narrowBoost = aspect < 1.35 ? (1.35 - aspect) * 14.0 : 0.0;
        CameraRig fit = findClearRig(mc.level, activeFrame, TableGeometry.PLAY_CANDIDATES, aspect, narrowBoost, anchors, true);
        if (fit == null) {
            lastFallbackReason = "play_camera_obstructed";
            return false;
        }
        resolvedPlayRig = fit;
        resolvedPlayAim = activeFrame.worldPoint(fit.aim());
        resolvedPlayEye = activeFrame.worldPoint(fit.eye());
        resolvedPlayFov = Math.min(82.0, fit.verticalFovDeg() + narrowBoost);

        Pose cur = currentPoseInternal();
        float[] playAngles = lookAngles(resolvedPlayEye, resolvedPlayAim);
        boolean instant = ClientConfig.cameraMode() == ClientConfig.CameraMode.INSTANT
                || ClientConfig.get(ClientConfig.REDUCED_MOTION)
                || !isPathClear(mc.level, activeFrame.pos(), cur.pos, resolvedPlayEye);
        startTransition(Mode.TO_PLAY, cur.pos, cur.yaw, cur.pitch, cur.fovDeg,
                resolvedPlayEye, playAngles[0], playAngles[1], resolvedPlayFov,
                instant ? 0.0 : TO_PLAY_MS, instant ? 0.0 : 0.12);
        if (instant) mode = Mode.PLAYING_FROZEN;
        return true;
    }

    /** Immediately completes an in-flight transition (single skip action without confirming seal or injecting notes). */
    public static void skipTransition() {
        if (mode == Mode.APPROACH) {
            transitionDurationMs = 0.0;
            mode = Mode.WORKING;
        } else if (mode == Mode.TO_PLAY) {
            transitionDurationMs = 0.0;
            mode = Mode.PLAYING_FROZEN;
        } else if (mode == Mode.READBACK) {
            transitionDurationMs = 0.0;
            mode = Mode.WORKING;
        }
    }

    /** Gently lowers back toward the working view after authoritative resolution arrives. */
    public static void moveToReadback(boolean shorten) {
        if (activeFrame == null || mode == Mode.INACTIVE) return;
        if (noCameraMove) {
            mode = Mode.WORKING;
            return;
        }
        if (resolvedWorkEye == null || resolvedWorkAim == null) return;
        Pose cur = currentPoseInternal();
        float[] workAngles = lookAngles(resolvedWorkEye, resolvedWorkAim);
        boolean instant = ClientConfig.cameraMode() == ClientConfig.CameraMode.INSTANT
                || ClientConfig.get(ClientConfig.REDUCED_MOTION);
        double dur = instant ? 0.0 : (shorten ? 280.0 : READBACK_MS);
        startTransition(Mode.READBACK, cur.pos, cur.yaw, cur.pitch, cur.fovDeg,
                resolvedWorkEye, workAngles[0], workAngles[1], resolvedWorkFov, dur, 0.0);
        if (instant) mode = Mode.WORKING;
    }

    /** Returns camera ownership to the player; {@code smooth} blends back to live ordinary camera. */
    public static void release(boolean smooth) {
        if (mode == Mode.INACTIVE) return;
        if (noCameraMove || !smooth || !liveCaptured
                || ClientConfig.cameraMode() == ClientConfig.CameraMode.INSTANT
                || ClientConfig.get(ClientConfig.REDUCED_MOTION)) {
            hardReset();
            return;
        }
        Pose cur = currentPoseInternal();
        startTransition(Mode.EXITING, cur.pos, cur.yaw, cur.pitch, cur.fovDeg,
                livePos, liveYaw, livePitch, liveFov, EXIT_MS, 0.0);
    }

    public static void hardReset() {
        mode = Mode.INACTIVE;
        activeFrame = null;
        noCameraMove = false;
        expectedAppliedPos = null;
        renderedFramesWithOverride = 0;
        cameraMixinFrames = 0;
        driftFrames = 0;
        FocusCoordinatorBridge.release(TableFocus.OWNER_ID);
    }

    // ---- CameraMixin & ViewportEvent hooks -----------------------------------------------------------------------

    /**
     * Called from {@code CameraMixin} at {@code Camera#setup} {@code TAIL}, ONLY on the main camera.
     * Captures live game pose first, then returns our override pose if active.
     */
    @Nullable
    public static Pose onCameraSetup(Camera camera, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            hardReset();
            return null;
        }
        livePos = camera.getPosition();
        liveYaw = camera.getYRot();
        livePitch = camera.getXRot();
        liveFov = mc.options.fov().get();
        liveCaptured = true;

        if (mode == Mode.INACTIVE || noCameraMove) return null;
        if (mc.getCameraEntity() != mc.player) {
            hardReset();
            return null;
        }

        cameraMixinFrames++;
        if (mode == Mode.EXITING) {
            // Track live destination so exiting blends directly into the moving player's ordinary view.
            toPos = livePos;
            toYaw = liveYaw;
            toPitch = livePitch;
            toFov = liveFov;
        }

        Pose pose = currentPoseInternal();
        if (mode == Mode.APPROACH && transitionProgress() >= 1.0) mode = Mode.WORKING;
        else if (mode == Mode.TO_PLAY && transitionProgress() >= 1.0) mode = Mode.PLAYING_FROZEN;
        else if (mode == Mode.READBACK && transitionProgress() >= 1.0) mode = Mode.WORKING;
        else if (mode == Mode.EXITING && transitionProgress() >= 1.0) {
            hardReset();
            return null;
        }

        expectedAppliedPos = pose.pos;
        boolean hideSelf = pose.pos.distanceToSqr(mc.player.getEyePosition(partialTick)) > 0.04;
        return new Pose(pose.pos, pose.yaw, pose.pitch, pose.fovDeg, hideSelf);
    }

    /** Called from {@code ViewportEvent.ComputeFov} when {@code event.usedConfiguredFov()} is true. */
    public static double overrideFov(double currentFov) {
        if (mode == Mode.INACTIVE || noCameraMove) return currentFov;
        return currentPoseInternal().fovDeg;
    }

    /**
     * Called once per rendered frame at {@code AFTER_SOLID_BLOCKS} to verify the camera hook actually applied and
     * wasn't silently overridden by another camera mod. Returns false if ownership was lost and fallback should trigger.
     */
    public static boolean verifyRenderedCamera(Vec3 actualCameraPos) {
        if (mode == Mode.INACTIVE || noCameraMove || mode == Mode.EXITING) return true;
        renderedFramesWithOverride++;
        if (renderedFramesWithOverride >= 4 && cameraMixinFrames == 0) {
            lastFallbackReason = "camera_hook_missing";
            return false;
        }
        if (expectedAppliedPos != null && actualCameraPos.distanceTo(expectedAppliedPos) > 0.08) {
            if (++driftFrames > 6) {
                lastFallbackReason = "camera_overridden";
                return false;
            }
        } else {
            driftFrames = 0;
        }
        return true;
    }

    // ---- interpolation & collision checks ------------------------------------------------------------------------

    private static void startTransition(Mode nextMode, Vec3 fPos, float fYaw, float fPitch, double fFov,
                                        Vec3 tPos, float tYaw, float tPitch, double tFov,
                                        double durationMs, double lift) {
        mode = nextMode;
        fromPos = fPos;
        fromYaw = fYaw;
        fromPitch = fPitch;
        fromFov = fFov;
        toPos = tPos;
        toYaw = tYaw;
        toPitch = tPitch;
        toFov = tFov;
        arcLift = lift;
        transitionStartNanos = System.nanoTime();
        transitionDurationMs = Math.max(0.0, durationMs);
    }

    private static double transitionProgress() {
        if (transitionDurationMs <= 1e-3) return 1.0;
        double elapsedMs = (System.nanoTime() - transitionStartNanos) / 1_000_000.0;
        return Math.max(0.0, Math.min(1.0, elapsedMs / transitionDurationMs));
    }

    private static Pose currentPoseInternal() {
        double p = transitionProgress();
        double e = TableGeometry.smootherstep(p);
        Vec3 pos = fromPos.lerp(toPos, e);
        if (arcLift > 0.0 && p > 0.0 && p < 1.0) {
            pos = pos.add(0.0, arcLift * Math.sin(Math.PI * p), 0.0);
        }
        float yaw = lerpAngle(fromYaw, toYaw, (float) e);
        float pitch = fromPitch + (toPitch - fromPitch) * (float) e;
        double fov = lerpFovTangent(fromFov, toFov, e);
        return new Pose(pos, yaw, pitch, fov, false);
    }

    @Nullable
    private static CameraRig findClearRig(Level level, TableFrame frame, CameraRig[] baseCandidates,
                                          double aspect, double narrowBoost, int anchors, boolean checkPlayReadability) {
        // Test base candidates first, then subtle player-side pitch/distance variations (capped candidate count).
        double[] pitchTweaks = {0.0, -4.0, 4.0};
        for (CameraRig base : baseCandidates) {
            for (double dp : pitchTweaks) {
                CameraRig rig = dp == 0.0 ? base
                        : new CameraRig(base.id() + "_adj", base.aim(), Math.max(36.0, Math.min(76.0, base.pitchDeg() + dp)),
                        base.verticalFovDeg() + narrowBoost, base.distancePx());
                if (checkPlayReadability && !TableGeometry.isPlayRigReadable(rig, aspect, anchors)) continue;
                Vec3 eye = frame.worldPoint(rig.eye());
                if (!hasHeadroom(level, frame.pos(), eye)) continue;
                if (!isPointClearlyVisible(level, frame.pos(), eye, frame.worldPoint(TableGeometry.TARGET_PLAY_CENTER))) continue;
                if (!isPointClearlyVisible(level, frame.pos(), eye, frame.worldPoint(TableGeometry.BOOK_PLAY_CENTER))) continue;
                if (checkPlayReadability) {
                    boolean contactsClear = true;
                    int lanes = TableGeometry.laneCount(anchors);
                    for (int l = 0; l < lanes; l++) {
                        if (!isPointClearlyVisible(level, frame.pos(), eye, frame.worldPoint(TableGeometry.contact(l, anchors)))) {
                            contactsClear = false;
                            break;
                        }
                    }
                    if (!contactsClear) continue;
                }
                return rig;
            }
        }
        return null;
    }

    private static boolean hasHeadroom(Level level, BlockPos tablePos, Vec3 eye) {
        AABB box = new AABB(eye.x - CLEARANCE_RADIUS, eye.y - CLEARANCE_RADIUS, eye.z - CLEARANCE_RADIUS,
                eye.x + CLEARANCE_RADIUS, eye.y + CLEARANCE_RADIUS, eye.z + CLEARANCE_RADIUS);
        int minX = (int) Math.floor(box.minX), maxX = (int) Math.floor(box.maxX);
        int minY = (int) Math.floor(box.minY), maxY = (int) Math.floor(box.maxY);
        int minZ = (int) Math.floor(box.minZ), maxZ = (int) Math.floor(box.maxZ);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    cursor.set(x, y, z);
                    if (cursor.equals(tablePos)) continue;
                    if (!level.isLoaded(cursor)) return false;
                    VoxelShape shape = level.getBlockState(cursor).getCollisionShape(level, cursor);
                    if (shape.isEmpty()) continue;
                    for (AABB aabb : shape.toAabbs()) {
                        if (aabb.move(x, y, z).intersects(box)) return false;
                    }
                }
            }
        }
        return true;
    }

    private static boolean isPointClearlyVisible(Level level, BlockPos tablePos, Vec3 eye, Vec3 target) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return false;
        BlockHitResult hit = level.clip(new ClipContext(eye, target, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() == HitResult.Type.MISS) return true;
        if (hit.getBlockPos().equals(tablePos)) return true;
        return hit.getLocation().distanceToSqr(eye) >= target.distanceToSqr(eye) - 0.02;
    }

    private static boolean isPathClear(Level level, BlockPos tablePos, Vec3 start, Vec3 end) {
        for (int i = 1; i < 8; i++) {
            Vec3 sample = start.lerp(end, i / 8.0);
            if (!hasHeadroom(level, tablePos, sample)) return false;
        }
        return true;
    }

    /** Shortest-path Minecraft yaw/pitch looking from {@code eye} toward {@code target}. */
    public static float[] lookAngles(Vec3 eye, Vec3 target) {
        Vec3 d = target.subtract(eye);
        double horiz = Math.sqrt(d.x * d.x + d.z * d.z);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, horiz));
        return new float[]{yaw, pitch};
    }

    /** Shortest-path angle blend handling ±180° yaw wrap cleanly. */
    public static float lerpAngle(float from, float to, float t) {
        float delta = ((to - from) % 360.0F + 540.0F) % 360.0F - 180.0F;
        return from + delta * t;
    }

    private static double lerpFovTangent(double aDeg, double bDeg, double t) {
        double ta = Math.tan(Math.toRadians(aDeg) * 0.5);
        double tb = Math.tan(Math.toRadians(bDeg) * 0.5);
        if (ta <= 1e-4 || tb <= 1e-4) return aDeg + (bDeg - aDeg) * t;
        return Math.toDegrees(2.0 * Math.atan(ta * Math.pow(tb / ta, t)));
    }

    private TableCamera() {}
}
