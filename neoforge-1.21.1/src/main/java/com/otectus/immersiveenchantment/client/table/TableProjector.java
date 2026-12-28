package com.otectus.immersiveenchantment.client.table;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import javax.annotation.Nullable;

/**
 * Captures the actual camera projection, view rotation and world position together from
 * {@link RenderLevelStageEvent.Stage#AFTER_SOLID_BLOCKS} and provides matching forward projection and
 * ray-unprojection for picking and screen-space labels.
 */
public final class TableProjector {
    public record Ray(Vec3 origin, Vec3 dir) {
        public Vec3 at(double t) {
            return origin.add(dir.scale(t));
        }
    }

    private static final Matrix4f PROJECTION = new Matrix4f();
    private static final Matrix4f VIEW = new Matrix4f();
    private static final Matrix4f VP = new Matrix4f();
    private static final Matrix4f INV_VP = new Matrix4f();
    @Nullable private static Vec3 cameraPos;
    private static boolean valid;
    private static long captureFrame;
    private static int lastGuiWidth = -1;
    private static int lastGuiHeight = -1;
    private static int lastFbWidth = -1;
    private static int lastFbHeight = -1;

    public static void capture(RenderLevelStageEvent event, long frameId) {
        Matrix4f proj = event.getProjectionMatrix();
        // In 1.21.1, LevelRenderer passes frustumMatrix via getModelViewMatrix() while PoseStack starts at identity.
        Matrix4f view = new Matrix4f(event.getModelViewMatrix()).mul(event.getPoseStack().last().pose());
        PROJECTION.set(proj);
        VIEW.set(view);
        VP.set(proj).mul(view);
        float det = VP.determinant();
        if (!Float.isFinite(det) || Math.abs(det) < 1e-10F) {
            valid = false;
            return;
        }
        INV_VP.set(VP).invert();
        cameraPos = event.getCamera().getPosition();
        Minecraft mc = Minecraft.getInstance();
        lastGuiWidth = mc.getWindow().getGuiScaledWidth();
        lastGuiHeight = mc.getWindow().getGuiScaledHeight();
        lastFbWidth = mc.getWindow().getWidth();
        lastFbHeight = mc.getWindow().getHeight();
        captureFrame = frameId;
        valid = true;
    }

    /** Test/pure capture helper using explicit matrices and camera origin. */
    public static void captureRaw(Matrix4f proj, Matrix4f view, Vec3 cam, int guiWidth, int guiHeight, long frameId) {
        PROJECTION.set(proj);
        VIEW.set(view);
        VP.set(proj).mul(view);
        float det = VP.determinant();
        if (!Float.isFinite(det) || Math.abs(det) < 1e-10F) {
            valid = false;
            return;
        }
        INV_VP.set(VP).invert();
        cameraPos = cam;
        lastGuiWidth = guiWidth;
        lastGuiHeight = guiHeight;
        lastFbWidth = guiWidth;
        lastFbHeight = guiHeight;
        captureFrame = frameId;
        valid = true;
    }

    public static boolean isValid() {
        if (!valid || cameraPos == null) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.getWindow() != null) {
            if (mc.getWindow().getGuiScaledWidth() != lastGuiWidth
                    || mc.getWindow().getGuiScaledHeight() != lastGuiHeight
                    || mc.getWindow().getWidth() != lastFbWidth
                    || mc.getWindow().getHeight() != lastFbHeight) {
                return false;
            }
        }
        return true;
    }

    public static boolean isValidHeadless() {
        return valid && cameraPos != null && lastGuiWidth > 0 && lastGuiHeight > 0;
    }

    public static long captureFrame() {
        return captureFrame;
    }

    @Nullable
    public static Vec3 cameraPos() {
        return cameraPos;
    }

    /** Computes forward depth along camera optical axis for world point {@code world}. */
    public static double forwardDepth(Vec3 world) {
        if (!valid || cameraPos == null) return 1.0;
        Vec3 rel = world.subtract(cameraPos);
        Vector4f viewPos = VIEW.transform(new Vector4f((float) rel.x, (float) rel.y, (float) rel.z, 1.0F));
        return -viewPos.z;
    }

    /** Projects a world point to GUI coordinates {@code [guiX, guiY]}, or null if behind the camera. */
    @Nullable
    public static double[] project(Vec3 world) {
        if (!valid || cameraPos == null || lastGuiWidth <= 0 || lastGuiHeight <= 0) return null;
        return project(world, lastGuiWidth, lastGuiHeight);
    }

    @Nullable
    public static double[] project(Vec3 world, double guiWidth, double guiHeight) {
        if (!valid || cameraPos == null) return null;
        Vec3 rel = world.subtract(cameraPos);
        Vector4f clip = VP.transform(new Vector4f((float) rel.x, (float) rel.y, (float) rel.z, 1.0F));
        if (!Float.isFinite(clip.w) || clip.w <= 1e-4F) return null;
        double ndcX = clip.x / clip.w;
        double ndcY = clip.y / clip.w;
        if (!Double.isFinite(ndcX) || !Double.isFinite(ndcY)) return null;
        return new double[]{
                (ndcX + 1.0) * 0.5 * guiWidth,
                (1.0 - ndcY) * 0.5 * guiHeight
        };
    }

    /** Unprojects GUI coordinates {@code (guiX, guiY)} into a world-space ray. */
    @Nullable
    public static Ray ray(double guiX, double guiY) {
        if (!valid || cameraPos == null || lastGuiWidth <= 0 || lastGuiHeight <= 0) return null;
        return ray(guiX, guiY, lastGuiWidth, lastGuiHeight);
    }

    @Nullable
    public static Ray ray(double guiX, double guiY, double guiWidth, double guiHeight) {
        if (!valid || cameraPos == null || guiWidth <= 0 || guiHeight <= 0) return null;
        float ndcX = (float) (2.0 * guiX / guiWidth - 1.0);
        float ndcY = (float) (1.0 - 2.0 * guiY / guiHeight);
        // Use z = -1 and z = 0 to avoid far-plane precision loss.
        Vector4f near = INV_VP.transform(new Vector4f(ndcX, ndcY, -1.0F, 1.0F));
        Vector4f mid = INV_VP.transform(new Vector4f(ndcX, ndcY, 0.0F, 1.0F));
        if (!Float.isFinite(near.w) || !Float.isFinite(mid.w) || Math.abs(near.w) < 1e-7F || Math.abs(mid.w) < 1e-7F) {
            return null;
        }
        near.div(near.w);
        mid.div(mid.w);
        Vec3 n = new Vec3(near.x, near.y, near.z);
        Vec3 m = new Vec3(mid.x, mid.y, mid.z);
        Vec3 dir = m.subtract(n);
        if (dir.lengthSqr() < 1e-12 || !Double.isFinite(dir.x + dir.y + dir.z)) return null;
        return new Ray(cameraPos.add(n), dir.normalize());
    }

    /**
     * Intersects {@code ray} with an oriented rectangle defined by {@code center} and orthogonal half-extents
     * {@code halfU}, {@code halfV}. Rejects back-facing hits if {@code frontOnly} is true (normal = halfU x halfV).
     * Returns positive distance along the ray, or -1 on miss.
     */
    public static double intersectRect(Ray ray, Vec3 center, Vec3 halfU, Vec3 halfV, boolean frontOnly) {
        Vec3 normal = halfU.cross(halfV);
        double denom = ray.dir().dot(normal);
        if (Math.abs(denom) < 1e-8) return -1.0;
        if (frontOnly && denom > 0.0) return -1.0;
        double t = center.subtract(ray.origin()).dot(normal) / denom;
        if (!(t > 0.0)) return -1.0;
        Vec3 d = ray.at(t).subtract(center);
        double u = d.dot(halfU) / halfU.lengthSqr();
        double v = d.dot(halfV) / halfV.lengthSqr();
        return Math.abs(u) <= 1.0 && Math.abs(v) <= 1.0 ? t : -1.0;
    }

    /** Current vertical FOV extracted from captured projection matrix, in degrees. */
    public static double capturedFovDeg() {
        if (!valid || Math.abs(PROJECTION.m11()) < 1e-6F) return 70.0;
        return Math.toDegrees(2.0 * Math.atan(1.0 / PROJECTION.m11()));
    }

    public static void clear() {
        valid = false;
        cameraPos = null;
        lastGuiWidth = -1;
        lastGuiHeight = -1;
    }

    private TableProjector() {}
}
