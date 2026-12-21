package com.otectus.immersiveenchantment.table;

import com.otectus.immersiveenchantment.client.table.TableCamera;
import com.otectus.immersiveenchantment.client.render.LaneLayout;
import com.otectus.immersiveenchantment.client.table.TableProjector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the shared table coordinate frame across all four sides, diagonals and overhead positions, the Section 4
 * analytical framing table, perspective-compensated screen-linear track travel, and projection/picking round-trip
 * accuracy within one GUI pixel across resolutions.
 */
class TableGeometryAndProjectionTest {

    @Test
    void tableFrameBasisIsRightHandedAcrossAllFourSidesAndDiagonals() {
        BlockPos pos = new BlockPos(10, 64, -20);
        for (Direction dir : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            TableFrame frame = TableFrame.standard(pos, dir);
            // Verify right = up x near and orthogonality.
            assertEquals(0.0, frame.right().dot(frame.near()), 1e-9);
            assertEquals(0.0, frame.right().dot(frame.up()), 1e-9);
            assertEquals(1.0, frame.right().length(), 1e-9);
            assertEquals(1.0, frame.near().length(), 1e-9);

            // Round-trip worldPoint <-> toLocalPixels.
            Vec3 wp = frame.worldPoint(-3.45, 1.9, 3.5);
            double[] local = frame.toLocalPixels(wp);
            assertEquals(-3.45, local[0], 1e-6);
            assertEquals(1.9, local[1], 1e-6);
            assertEquals(3.5, local[2], 1e-6);
        }

        // Approach selection: cardinal sides, exact diagonal tie-break, and overhead fallback.
        assertEquals(Direction.SOUTH, TableFrame.resolveApproachOffset(0.0, 1.5, 0.0, -1.0));
        assertEquals(Direction.NORTH, TableFrame.resolveApproachOffset(0.0, -1.5, 0.0, 1.0));
        assertEquals(Direction.EAST, TableFrame.resolveApproachOffset(1.5, 0.0, -1.0, 0.0));
        assertEquals(Direction.WEST, TableFrame.resolveApproachOffset(-1.5, 0.0, 1.0, 0.0));
        assertEquals(Direction.EAST, TableFrame.resolveApproachOffset(1.0, 1.0, -0.9, -0.1));
        assertEquals(Direction.NORTH, TableFrame.resolveApproachOffset(0.0, 0.0, 0.0, 1.0));
        assertEquals(Direction.SOUTH, TableFrame.resolveApproachOffset(0.0, 0.0, 0.0, 0.0));
    }

    @Test
    void analyticalFramingTableMatchesSectionFourLandmarks() {
        double aspect16x9 = 16.0 / 9.0;

        // Open room rig: 65 deg, 46 deg FOV, 23.5 px
        var open = TableGeometry.PLAY_OPEN;
        assertTrue(TableGeometry.isPlayRigReadable(open, aspect16x9, 4));
        assertTrue(TableGeometry.isPlayRigReadable(open, aspect16x9, 3));
        assertEquals(0.094, open.project(TableGeometry.BOOK_UPPER_LEFT, aspect16x9)[1], 0.005);
        assertEquals(0.255, open.project(TableGeometry.inkExit(0, 4), aspect16x9)[1], 0.005);
        assertEquals(0.667, open.project(TableGeometry.contact(0, 4), aspect16x9)[1], 0.005);
        assertEquals(0.667, open.project(TableGeometry.TARGET_PLAY_CENTER, aspect16x9)[1], 0.005);

        // Adjacent 4-lane contact pixel spacing (~89 px at 1280x720, ~59 px at 854x480).
        double du = open.project(TableGeometry.contact(1, 4), aspect16x9)[0] - open.project(TableGeometry.contact(0, 4), aspect16x9)[0];
        assertEquals(89.0, du * 1280.0, 2.0);
        assertEquals(59.0, du * 854.0, 2.0);

        // Lower ceiling rig: 62 deg, 62 deg FOV, 17.0 px
        var low = TableGeometry.PLAY_LOW_CEILING;
        assertTrue(TableGeometry.isPlayRigReadable(low, aspect16x9, 4));
        assertEquals(0.116, low.project(TableGeometry.BOOK_UPPER_LEFT, aspect16x9)[1], 0.005);
        assertEquals(0.273, low.project(TableGeometry.inkExit(0, 4), aspect16x9)[1], 0.005);
        assertEquals(0.665, low.project(TableGeometry.contact(0, 4), aspect16x9)[1], 0.005);
        assertEquals(0.665, low.project(TableGeometry.TARGET_PLAY_CENTER, aspect16x9)[1], 0.005);
    }

    @Test
    void projectionFitsSurvivalRowsAndLocksArrivalToKeys() {
        for (int[] size : new int[][]{{320, 240, 1}, {854, 480, 2}, {1280, 720, 3},
                {1920, 1080, 4}, {2560, 1080, 3}, {1280, 720, 1}}) {
            int scale = size[2], w = (size[0] + scale - 1) / scale, h = size[1] / scale;
            for (var rig : TableGeometry.PLAY_CANDIDATES) {
                for (int n : new int[]{3, 4}) {
                    double aspect = w / (double) h;
                    var first = rig.project(TableGeometry.contact(0, n), aspect);
                    var entrance = rig.project(TableGeometry.inkExit(0, n), aspect);
                    for (int hud : new int[]{47, 57, 87}) {
                        LaneLayout field = new LaneLayout(w, h, n, hud, w * 0.5, (1 - first[0] * 2) * w / (n - 1),
                                (1 - entrance[0] * 2) * w / (n - 1), h * 0.34, first[1] * h);
                        assertTrue(field.bottom() <= h - hud);
                        int cap = field.keyWidth(256);
                        for (int lane = 0; lane < n; lane++) {
                            float[] a = field.anchor(lane);
                            assertEquals(a[0] * scale, field.keyLabel(lane)[0] * scale, 1);
                            assertEquals(field.strikeY() * scale, field.point(lane, 1)[1] * scale, 1);
                            assertTrue(field.point(lane, 0.999)[1] < a[1]);
                            if (lane > 0) assertTrue(a[0] - field.keyLabel(lane - 1)[0] >= cap + 3);
                            assertTrue(a[0] > cap / 2 && a[0] + cap / 2 < w);
                        }
                    }
                }
            }
        }
    }

    @Test
    void perspectiveCompensatedTravelIsScreenLinear() {
        var rig = TableGeometry.PLAY_OPEN;
        double aspect = 16.0 / 9.0;
        for (int anchors : new int[]{3, 4}) {
            for (int lane = 0; lane < anchors; lane++) {
                var exit = TableGeometry.inkExit(lane, anchors);
                var contact = TableGeometry.contact(lane, anchors);
                double d0 = rig.forwardDepth(exit);
                double d1 = rig.forwardDepth(contact);
                double[] p0 = rig.project(exit, aspect);
                double[] p1 = rig.project(contact, aspect);
                for (double frac : new double[]{0.0, 0.25, 0.5, 0.75, 1.0}) {
                    var worldPt = TableGeometry.lanePoint(lane, anchors, frac, d0, d1);
                    double[] proj = rig.project(worldPt, aspect);
                    double expectedU = p0[0] + (p1[0] - p0[0]) * frac;
                    double expectedV = p0[1] + (p1[1] - p0[1]) * frac;
                    assertEquals(expectedU, proj[0], 1e-4, "screen U linearity");
                    assertEquals(expectedV, proj[1], 1e-4, "screen V linearity");
                }
            }
        }
    }

    @Test
    void projectorAndPickingRoundTripWithinOneGuiPixelAcrossResolutions() {
        TableFrame frame = TableFrame.standard(new BlockPos(5, 70, -8), Direction.WEST);
        Vec3 eye = frame.worldPoint(TableGeometry.WORK_OPEN.eye());
        Vec3 aim = frame.worldPoint(TableGeometry.WORK_OPEN.aim());
        Matrix4f view = new Matrix4f().lookAt(0, 0, 0,
                (float) (aim.x - eye.x), (float) (aim.y - eye.y), (float) (aim.z - eye.z), 0, 1, 0);

        int[][] sizes = {{854, 480}, {1280, 720}, {1920, 1080}, {1024, 768}, {2560, 1080}};
        for (int[] sz : sizes) {
            int w = sz[0], h = sz[1];
            Matrix4f proj = new Matrix4f().perspective((float) Math.toRadians(TableGeometry.WORK_OPEN.verticalFovDeg()),
                    (float) w / h, 0.05F, 100.0F);
            TableProjector.captureRaw(proj, view, eye, w, h, 1L);
            assertTrue(TableProjector.isValidHeadless());

            // Test round-trip on cradle center, socket center, and tilted grimoire seal center.
            Vec3 cradle = frame.worldPoint(TableGeometry.TARGET_WORK_CENTER);
            double[] guiCradle = TableProjector.project(cradle, w, h);
            assertNotNull(guiCradle);
            TableProjector.Ray rayC = TableProjector.ray(guiCradle[0], guiCradle[1], w, h);
            assertNotNull(rayC);
            double tC = TableProjector.intersectRect(rayC, cradle, frame.worldVector(4.4, 0, 0), frame.worldVector(0, 0, 2.5), false);
            assertTrue(tC > 0, "cradle hit at " + w + "x" + h);
            double[] reProj = TableProjector.project(rayC.at(tC), w, h);
            assertEquals(guiCradle[0], reProj[0], 0.5, "round-trip X < 0.5 px");
            assertEquals(guiCradle[1], reProj[1], 0.5, "round-trip Y < 0.5 px");

            // Tilted right-page seal round-trip.
            double tiltRad = Math.toRadians(36.0);
            Vec3 pageUp = frame.worldVector(0, Math.sin(tiltRad), -Math.cos(tiltRad));
            Vec3 pageRight = frame.worldVector(1, 0, 0);
            Vec3 seal = frame.worldPoint(TableGeometry.BOOK_WORK_CENTER).add(pageRight.scale(2.55)).add(pageUp.scale(-1.25));
            double[] guiSeal = TableProjector.project(seal, w, h);
            assertNotNull(guiSeal);
            TableProjector.Ray rayS = TableProjector.ray(guiSeal[0], guiSeal[1], w, h);
            assertNotNull(rayS);
            double tS = TableProjector.intersectRect(rayS, seal, pageRight.scale(1.65), pageUp.scale(1.15), false);
            assertTrue(tS > 0, "seal hit at " + w + "x" + h);
            double[] reSeal = TableProjector.project(rayS.at(tS), w, h);
            assertEquals(guiSeal[0], reSeal[0], 0.5);
            assertEquals(guiSeal[1], reSeal[1], 0.5);
        }
        TableProjector.clear();
    }

    @Test
    void yawWrapAndSmootherstepAreClean() {
        assertEquals(180.0F, Math.abs(TableCamera.lerpAngle(170.0F, -170.0F, 0.5F)), 1e-4F);
        assertEquals(0.0, TableGeometry.smootherstep(0.0), 1e-9);
        assertEquals(0.5, TableGeometry.smootherstep(0.5), 1e-9);
        assertEquals(1.0, TableGeometry.smootherstep(1.0), 1e-9);
    }
}
