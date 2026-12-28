package com.otectus.immersiveenchantment.client.render.table;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookPageLayoutTest {
    @Test
    void projectedLandmarksMatchDocumentedPhysicalCenters() {
        BookPageLayout.Layout layout = BookPageLayout.projected(300.0, 180.0, 20.0, 0.0, 0.0, -16.0);
        assertEquals(249, layout.bookmarks()[0].centerX(), 1);
        assertEquals(157, layout.bookmarks()[0].centerY(), 1);
        assertEquals(249, layout.bookmarks()[1].centerX(), 1);
        assertEquals(180, layout.bookmarks()[1].centerY(), 1);
        assertEquals(351, layout.seal().centerX(), 1);
        assertEquals(204, layout.seal().centerY(), 1);
    }

    @Test
    void controlsCenterOnTheirOwnLeafWithRoomForThePageFrame() {
        var layout = BookPageLayout.CANVAS;
        var left = layout.leftPage();
        var right = layout.rightPage();
        assertEquals(layout.book().centerX() * 2, left.centerX() + right.centerX(), 1);
        assertEquals(right.centerX(), layout.seal().centerX());
        assertTrue(layout.seal().bottom() <= right.bottom() - 4);
        for (var row : layout.bookmarks()) {
            assertEquals(left.centerX(), row.centerX());
            assertTrue(row.x() >= left.x() && row.right() <= left.right());
            assertTrue(row.y() >= left.y() + 4 && row.bottom() <= left.bottom() - 4);
        }
    }

    @Test
    void expandedRowsAreSeparateAndStayInsideBook() {
        BookPageLayout.Layout layout = BookPageLayout.expanded(1280, 720);
        assertTrue(layout.book().width() <= 560);
        assertTrue(layout.book().height() <= 300);
        for (BookPageLayout.Rect row : layout.bookmarks()) {
            assertTrue(layout.book().contains(row.centerX(), row.centerY()));
        }
        assertFalse(layout.bookmarks()[0].contains(layout.bookmarks()[2].centerX(), layout.bookmarks()[2].centerY()));
        assertTrue(layout.book().contains(layout.seal().centerX(), layout.seal().centerY()));
    }

    @Test
    void shearUsesSameBoundsForDrawingAndHitTesting() {
        BookPageLayout.Layout layout = BookPageLayout.projected(200.0, 100.0, 12.0, 1.0, -2.0, -10.0);
        BookPageLayout.Rect first = layout.bookmarks()[0];
        assertTrue(first.contains(first.centerX(), first.centerY()));
        assertFalse(first.contains(first.right(), first.bottom()));
    }

    @Test
    void roundTripEveryCornerAndRejectOuterMarginAndOppositePage() {
        for (var view : java.util.List.of(BookPageLayout.expanded(320, 240), BookPageLayout.expanded(850, 360),
                BookPageLayout.projected(213, 80, 11.5, 0.7, 0.5, -9.5))) {
            var t = new BookPageLayout.Transform(view.book());
            var canvas = BookPageLayout.CANVAS;
            for (var r : java.util.List.of(canvas.seal(), canvas.bookmarks()[0], canvas.bookmarks()[1], canvas.bookmarks()[2])) {
                for (double dx : new double[]{r.x() + 0.1, r.right() - 0.1}) {
                    for (double dy : new double[]{r.y() + 0.1, r.bottom() - 0.1}) {
                        double x = t.bounds().centerX() + dx * t.sx();
                        double y = t.bounds().centerY() + dy * t.sy();
                        assertTrue(r.contains(t.localX(x), t.localY(y)));
                        assertFalse(r.contains(t.localX(x) - r.width(), t.localY(y)));
                    }
                }
            }
            assertFalse(canvas.seal().contains(canvas.leftPage().centerX(), canvas.seal().centerY()));
        }
    }
}
