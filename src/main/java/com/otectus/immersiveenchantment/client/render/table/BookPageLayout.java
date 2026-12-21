package com.otectus.immersiveenchantment.client.render.table;

/** Pure geometry shared by grimoire drawing, picking and deterministic tests. */
public final class BookPageLayout {
    public static final double HALF_WIDTH = 5.1;
    public static final double HALF_HEIGHT = 3.2;
    private static final double PAGE_CENTER = HALF_WIDTH / 2;
    public static final double BOOKMARK_X = -PAGE_CENTER;
    public static final double[] BOOKMARK_Y = {1.45, 0.0, -1.45};
    public static final double SEAL_X = PAGE_CENTER;
    public static final double SEAL_Y = -1.5;

    public record Rect(int x, int y, int width, int height) {
        public int right() { return x + width; }
        public int bottom() { return y + height; }
        public int centerX() { return x + width / 2; }
        public int centerY() { return y + height / 2; }
        public boolean contains(double px, double py) {
            return px >= x && py >= y && px < right() && py < bottom();
        }
    }

    public record Layout(Rect book, Rect leftPage, Rect rightPage, Rect[] bookmarks, Rect seal) {}

    /** Maps exact physical page coordinates through the projected book-plane basis. */
    public static Layout projected(double centerX, double centerY,
                                   double rightXPerPixel, double rightYPerPixel,
                                   double upXPerPixel, double upYPerPixel) {
        Rect book = map(centerX, centerY, rightXPerPixel, rightYPerPixel, upXPerPixel, upYPerPixel,
                0.0, 0.0, HALF_WIDTH, HALF_HEIGHT);
        Rect left = map(centerX, centerY, rightXPerPixel, rightYPerPixel, upXPerPixel, upYPerPixel,
                -PAGE_CENTER, 0.0, 2.0, 2.5);
        Rect right = map(centerX, centerY, rightXPerPixel, rightYPerPixel, upXPerPixel, upYPerPixel,
                PAGE_CENTER, 0.0, 2.0, 2.5);
        Rect[] rows = new Rect[3];
        for (int i = 0; i < rows.length; i++) {
            rows[i] = map(centerX, centerY, rightXPerPixel, rightYPerPixel, upXPerPixel, upYPerPixel,
                    BOOKMARK_X, BOOKMARK_Y[i], 2.0, 0.65);
        }
        Rect seal = map(centerX, centerY, rightXPerPixel, rightYPerPixel, upXPerPixel, upYPerPixel,
                SEAL_X, SEAL_Y, 1.8, 0.55);
        return new Layout(book, left, right, rows, seal);
    }

    /** Read-mode layout retains the same logical landmarks at a large, stable GUI scale. */
    public static Layout expanded(int screenWidth, int screenHeight) {
        int width = Math.min(520, Math.min(screenWidth - 24, (screenHeight - 100) * 7 / 4));
        int height = width * 4 / 7;
        double sx = width / (HALF_WIDTH * 2.0);
        double sy = height / (HALF_HEIGHT * 2.0);
        return projected(screenWidth / 2.0, Math.max(34, (screenHeight - height) / 2.0 - 18) + height / 2.0,
                sx, 0.0, 0.0, -sy);
    }

    /** Scale the same canvas for drawing and inverse pointer mapping. */
    public static final Layout CANVAS = projected(0, 0, 22, 0, 0, -20);
    public record Transform(Rect bounds) {
        public float sx() { return bounds.width / (float) CANVAS.book.width; }
        public float sy() { return bounds.height / (float) CANVAS.book.height; }
        public double localX(double x) { return (x - bounds.centerX()) / sx(); }
        public double localY(double y) { return (y - bounds.centerY()) / sy(); }
    }

    private static Rect map(double cx, double cy, double rx, double ry, double ux, double uy,
                            double localX, double localY, double halfWidth, double halfHeight) {
        double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY;
        for (int ix = -1; ix <= 1; ix += 2) {
            for (int iy = -1; iy <= 1; iy += 2) {
                double x = cx + rx * (localX + ix * halfWidth) + ux * (localY + iy * halfHeight);
                double y = cy + ry * (localX + ix * halfWidth) + uy * (localY + iy * halfHeight);
                minX = Math.min(minX, x);
                minY = Math.min(minY, y);
                maxX = Math.max(maxX, x);
                maxY = Math.max(maxY, y);
            }
        }
        int x = (int) Math.floor(minX);
        int y = (int) Math.floor(minY);
        return new Rect(x, y, Math.max(1, (int) Math.ceil(maxX) - x), Math.max(1, (int) Math.ceil(maxY) - y));
    }

    private BookPageLayout() {}
}
