package com.otectus.immersiveenchantment.table;

/**
 * Pure pose-dependent geometry and projection math for the Living Grimoire table, measured in model pixels
 * (16 pixels = 1 block) in {@link TableFrame} local space: {@code x} screen-right, {@code h} up, {@code z} toward
 * the working player.
 *
 * <p>Kept free of Minecraft rendering dependencies so framing, perspective-compensated lane travel and landmark
 * layout can be verified directly in JUnit.
 */
public final class TableGeometry {
    /** A point in table-local model pixels {@code (x, h, z)}. */
    public record Pt(double x, double h, double z) {
        public Pt add(double dx, double dh, double dz) {
            return new Pt(x + dx, h + dh, z + dz);
        }

        public Pt lerp(Pt other, double t) {
            return new Pt(x + (other.x - x) * t, h + (other.h - h) * t, z + (other.z - z) * t);
        }
    }

    /** Analytical camera rig in table-local model pixels. */
    public record CameraRig(String id, Pt aim, double pitchDeg, double verticalFovDeg, double distancePx) {
        /** Camera position relative to table origin in model pixels: aim + (0, d*sin(theta), d*cos(theta)). */
        public Pt eye() {
            double rad = Math.toRadians(pitchDeg);
            return new Pt(aim.x, aim.h + distancePx * Math.sin(rad), aim.z + distancePx * Math.cos(rad));
        }

        /** Forward depth D from camera along optical axis for point {@code p}, in model pixels. */
        public double forwardDepth(Pt p) {
            double rad = Math.toRadians(pitchDeg);
            double dh = p.h - aim.h;
            double dz = p.z - aim.z;
            return distancePx - dh * Math.sin(rad) - dz * Math.cos(rad);
        }

        /**
         * Analytical normalized viewport projection {@code [u, v]} where {@code u} runs left-to-right [0..1]
         * and {@code v} runs top-to-bottom [0..1]. Returns null if depth is non-positive.
         */
        public double[] project(Pt p, double aspect) {
            double rad = Math.toRadians(pitchDeg);
            double dx = p.x - aim.x;
            double dh = p.h - aim.h;
            double dz = p.z - aim.z;
            double depth = distancePx - dh * Math.sin(rad) - dz * Math.cos(rad);
            if (depth <= 1e-4) return null;
            double halfTan = Math.tan(Math.toRadians(verticalFovDeg) * 0.5);
            double v = 0.5 + (dz * Math.sin(rad) - dh * Math.cos(rad)) / (2.0 * depth * halfTan);
            double u = 0.5 + dx / (2.0 * depth * aspect * halfTan);
            return new double[]{u, v};
        }
    }

    // ---- Playing landmarks (Section 4 reference rig) -------------------------------------------------------------

    public static final Pt BOOK_UPPER_LEFT = new Pt(-5.0, 5.0, -7.5);
    public static final Pt BOOK_UPPER_RIGHT = new Pt(5.0, 5.0, -7.5);
    public static final Pt BOOK_PLAY_CENTER = new Pt(0.0, 3.6, -6.4);
    public static final Pt BOOK_WORK_CENTER = new Pt(0.0, 4.4, -2.5);

    public static final double INK_EXIT_H = 2.6;
    public static final double INK_EXIT_Z = -5.35;
    public static final double CONTACT_H = 1.9;
    public static final double CONTACT_Z = 3.5;

    public static final double[] FOUR_INK_X = {-4.5, -1.5, 1.5, 4.5};
    public static final double[] FOUR_CONTACT_X = {-3.45, -1.15, 1.15, 3.45};
    public static final double[] THREE_INK_X = {-4.2, 0.0, 4.2};
    public static final double[] THREE_CONTACT_X = {-3.1, 0.0, 3.1};

    public static final Pt TARGET_PLAY_CENTER = new Pt(0.0, CONTACT_H, CONTACT_Z);
    public static final Pt TARGET_WORK_CENTER = new Pt(0.0, 0.9, 4.35);
    public static final double TARGET_ENVELOPE_WIDTH = 8.2;
    public static final double TARGET_ENVELOPE_DEPTH = 3.5;


    /** Three recessed lapis sockets on the working right shoulder. */
    public static final Pt[] FUEL_SOCKETS = {
            new Pt(5.35, 0.42, 1.55),
            new Pt(5.85, 0.42, 3.35),
            new Pt(5.35, 0.42, 5.15)
    };
    public static final Pt SOCKET_GROUP_CENTER = new Pt(5.55, 0.55, 3.35);
    /** Optional adapter action emblem (e.g., Easy Magic reroll) on the left shoulder. */
    public static final Pt EXTRA_ACTION_CENTER = new Pt(-5.65, 0.55, 3.35);

    // ---- Camera rigs ---------------------------------------------------------------------------------------------

    /** Three-quarter working view framing cradle, sockets, and both pages of the open grimoire. */
    public static final CameraRig WORK_OPEN = new CameraRig("work_open", new Pt(0.0, 2.25, 0.15), 46.0, 52.0, 22.0);
    public static final CameraRig WORK_COMPACT = new CameraRig("work_compact", new Pt(0.0, 2.15, 0.2), 43.0, 60.0, 16.5);

    /** Overhead rhythm play rigs (Section 4 analytical framing table). */
    public static final CameraRig PLAY_OPEN = new CameraRig("play_open", new Pt(0.0, 1.75, 0.0), 65.0, 46.0, 23.5);
    public static final CameraRig PLAY_LOW_CEILING = new CameraRig("play_low_ceiling", new Pt(0.0, 1.75, 0.0), 62.0, 62.0, 17.0);
    public static final CameraRig PLAY_TIGHT = new CameraRig("play_tight", new Pt(0.0, 1.75, 0.15), 58.0, 66.0, 14.5);

    public static final CameraRig[] WORK_CANDIDATES = {WORK_OPEN, WORK_COMPACT};
    public static final CameraRig[] PLAY_CANDIDATES = {PLAY_OPEN, PLAY_LOW_CEILING, PLAY_TIGHT};

    // ---- Track and lane helpers ----------------------------------------------------------------------------------

    public static int laneCount(int anchors) {
        return anchors >= 4 ? 4 : 3;
    }

    public static Pt inkExit(int lane, int anchors) {
        double[] xs = anchors >= 4 ? FOUR_INK_X : THREE_INK_X;
        int idx = Math.max(0, Math.min(xs.length - 1, lane));
        return new Pt(xs[idx], INK_EXIT_H, INK_EXIT_Z);
    }

    public static Pt contact(int lane, int anchors) {
        double[] xs = anchors >= 4 ? FOUR_CONTACT_X : THREE_CONTACT_X;
        int idx = Math.max(0, Math.min(xs.length - 1, lane));
        return new Pt(xs[idx], CONTACT_H, CONTACT_Z);
    }

    /**
     * Perspective-compensated world interpolation fraction along a straight segment with positive forward depths
     * {@code depth0} (source) and {@code depth1} (contact), so screen-space travel is linear in {@code screenFraction}.
     */
    public static double perspectiveWorldT(double screenFraction, double depth0, double depth1) {
        double p = Math.max(0.0, Math.min(1.0, screenFraction));
        if (depth0 <= 1e-4 || depth1 <= 1e-4) return p;
        double denom = (1.0 - p) * depth1 + p * depth0;
        if (denom <= 1e-9) return p;
        return (p * depth0) / denom;
    }

    /** World-local point along a lane at screen-linear progress {@code p} in [0, 1], compensated for perspective. */
    public static Pt lanePoint(int lane, int anchors, double progress, double depth0, double depth1) {
        Pt src = inkExit(lane, anchors);
        Pt dst = contact(lane, anchors);
        double t = perspectiveWorldT(progress, depth0, depth1);
        return src.lerp(dst, t);
    }

    /** Quintic smoothstep {@code 6t^5 - 15t^4 + 10t^3} for zero-jerk camera transitions. */
    public static double smootherstep(double t) {
        double c = Math.max(0.0, Math.min(1.0, t));
        return c * c * c * (c * (c * 6.0 - 15.0) + 10.0);
    }

    /**
     * Checks whether an analytical camera rig keeps the book top, ink exits, contacts and item inside
     * readable viewport bounds without clipping or excessive compression.
     */
    public static boolean isPlayRigReadable(CameraRig rig, double aspect, int anchors) {
        double[] top = rig.project(BOOK_UPPER_LEFT, aspect);
        double[] exit = rig.project(inkExit(0, anchors), aspect);
        double[] c0 = rig.project(contact(0, anchors), aspect);
        double[] c1 = rig.project(contact(1, anchors), aspect);
        double[] cLast = rig.project(contact(laneCount(anchors) - 1, anchors), aspect);
        double[] item = rig.project(TARGET_PLAY_CENTER, aspect);
        if (top == null || exit == null || c0 == null || c1 == null || cLast == null || item == null) {
            return false;
        }
        if (top[1] < 0.03 || item[1] > 0.86) return false;
        if (c0[1] - exit[1] < 0.24) return false;
        if (c0[0] < 0.08 || cLast[0] > 0.92) return false;
        return (c1[0] - c0[0]) >= 0.045;
    }

    private TableGeometry() {}
}
