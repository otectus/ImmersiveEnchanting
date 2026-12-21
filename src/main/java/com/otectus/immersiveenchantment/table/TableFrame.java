package com.otectus.immersiveenchantment.table;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * Immutable table-local coordinate system shared by rendering, picking, shadows, key label anchors and camera framing.
 *
 * <p>Origin sits at the center of the table's top surface: {@code (0.5, topHeight, 0.5)} relative to the block origin,
 * where {@code topHeight} defaults to {@code 12/16} for the standard enchanting table. Local coordinates {@code (x, h, z)}
 * are measured in model pixels (16 pixels = 1 block): {@code +x} points screen-right for the working player,
 * {@code +h} points world-up, and {@code +z} points from the table center toward the working player's approach side.
 */
public final class TableFrame {
    public static final double DEFAULT_SURFACE_HEIGHT = 12.0 / 16.0;
    public static final double PIXEL = 1.0 / 16.0;

    private final BlockPos pos;
    private final Direction approachSide;
    private final double surfaceHeight;
    private final Vec3 origin;
    private final Vec3 near;
    private final Vec3 right;
    private final Vec3 up;

    public TableFrame(BlockPos pos, Direction approachSide, double surfaceHeight) {
        this.pos = pos.immutable();
        this.approachSide = normalizeHorizontal(approachSide);
        this.surfaceHeight = Double.isFinite(surfaceHeight) ? Math.max(0.25, Math.min(1.5, surfaceHeight)) : DEFAULT_SURFACE_HEIGHT;
        this.origin = new Vec3(this.pos.getX() + 0.5, this.pos.getY() + this.surfaceHeight, this.pos.getZ() + 0.5);
        this.near = new Vec3(this.approachSide.getStepX(), 0.0, this.approachSide.getStepZ());
        this.up = new Vec3(0.0, 1.0, 0.0);
        // right = up x near: with near = SOUTH (0,0,1), right = EAST (1,0,0), which is screen-right looking north.
        this.right = this.up.cross(this.near);
    }

    public static TableFrame standard(BlockPos pos, Direction approachSide) {
        return new TableFrame(pos, approachSide, DEFAULT_SURFACE_HEIGHT);
    }

    /**
     * Resolves the frozen approach side from the working player's horizontal position relative to the table center,
     * with a deterministic tie-break from the player's look vector and a fixed {@link Direction#SOUTH} fallback.
     * Always yields a horizontal cardinal direction, even if the player stands directly above the table.
     */
    public static Direction resolveApproach(BlockPos tablePos, Vec3 playerPos, Vec3 lookVec) {
        double dx = playerPos.x - (tablePos.getX() + 0.5);
        double dz = playerPos.z - (tablePos.getZ() + 0.5);
        return resolveApproachOffset(dx, dz, lookVec.x, lookVec.z);
    }

    /** Pure math helper for unit testing approach selection across all sides, diagonals and overhead positions. */
    public static Direction resolveApproachOffset(double dx, double dz, double lookX, double lookZ) {
        double ax = Math.abs(dx);
        double az = Math.abs(dz);
        if (ax > 1e-4 || az > 1e-4) {
            if (Math.abs(ax - az) > 1e-4) {
                if (ax > az) return dx >= 0 ? Direction.EAST : Direction.WEST;
                return dz >= 0 ? Direction.SOUTH : Direction.NORTH;
            }
            // Exact diagonal tie-break: prefer the axis the player is facing more strongly against.
            double alx = Math.abs(lookX);
            double alz = Math.abs(lookZ);
            if (alx > alz + 1e-4) return dx >= 0 ? Direction.EAST : Direction.WEST;
            if (alz > alx + 1e-4) return dz >= 0 ? Direction.SOUTH : Direction.NORTH;
            return dz >= 0 ? Direction.SOUTH : Direction.NORTH;
        }
        // Standing directly over the center: face the opposite of the player's horizontal look direction.
        if (Math.abs(lookX) > 1e-4 || Math.abs(lookZ) > 1e-4) {
            if (Math.abs(lookX) > Math.abs(lookZ)) return lookX > 0 ? Direction.WEST : Direction.EAST;
            return lookZ > 0 ? Direction.NORTH : Direction.SOUTH;
        }
        return Direction.SOUTH;
    }

    public static Direction normalizeHorizontal(Direction dir) {
        return dir != null && dir.getAxis().isHorizontal() ? dir : Direction.SOUTH;
    }

    public BlockPos pos() {
        return pos;
    }

    public Direction approachSide() {
        return approachSide;
    }

    public double surfaceHeight() {
        return surfaceHeight;
    }

    public Vec3 origin() {
        return origin;
    }

    /** Horizontal unit vector pointing from table center toward the working player (+z). */
    public Vec3 near() {
        return near;
    }

    /** Horizontal unit vector pointing screen-right from the working player's viewpoint (+x). */
    public Vec3 right() {
        return right;
    }

    /** World up (+h). */
    public Vec3 up() {
        return up;
    }

    /** Converts model-pixel table coordinates {@code (x, h, z)} into world coordinates. */
    public Vec3 worldPoint(double xPx, double hPx, double zPx) {
        return origin.add(
                (right.x * xPx + near.x * zPx) * PIXEL,
                hPx * PIXEL,
                (right.z * xPx + near.z * zPx) * PIXEL);
    }

    public Vec3 worldPoint(TableGeometry.Pt p) {
        return worldPoint(p.x(), p.h(), p.z());
    }

    /** Converts a local model-pixel vector (no origin offset) into a world vector. */
    public Vec3 worldVector(double dxPx, double dhPx, double dzPx) {
        return new Vec3(
                (right.x * dxPx + near.x * dzPx) * PIXEL,
                dhPx * PIXEL,
                (right.z * dxPx + near.z * dzPx) * PIXEL);
    }

    /** Converts a world point into local model-pixel coordinates {@code [x, h, z]}. */
    public double[] toLocalPixels(Vec3 world) {
        Vec3 rel = world.subtract(origin);
        return new double[]{
                rel.dot(right) * 16.0,
                rel.y * 16.0,
                rel.dot(near) * 16.0
        };
    }

    /**
     * Yaw in degrees around world Y that aligns local {@code +x -> world +X, +z -> world +Z} with this frame's
     * {@code (right, up, near)} basis. Matches Minecraft PoseStack Y-rotation conventions.
     */
    public float frameYawDegrees() {
        return switch (approachSide) {
            case SOUTH -> 0.0F;
            case EAST -> 90.0F;
            case NORTH -> 180.0F;
            case WEST -> -90.0F;
            default -> 0.0F;
        };
    }
}
