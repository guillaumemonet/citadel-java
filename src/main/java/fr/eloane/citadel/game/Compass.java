package fr.eloane.citadel.game;

import fr.eloane.citadel.core.GameState;

/**
 * The compass needle from the COMPASS routine.
 *
 * The original draws a line from the centre at (16, 13) to a point 11 pixels out, obtained by
 * running (0, -11) through sv_rotate at the player's angle, into a one plane scratch patch of 32
 * by 27. {@code .l_RetComp} then puts the panel's own artwork back from {@code sv_CompasSav} and,
 * with {@code moveq #1,d7}, ORs the needle into plane 0 and clears it out of planes 1 to 4: the
 * needle is colour 1 of the complex's palette and everything else is the panel as drawn. So the
 * overlay is the needle alone, on nothing.
 */
final class Compass {

    private static final int W = 32;
    private static final int H = 27;
    private static final int CENTRE_X = 16;
    private static final int CENTRE_Y = 13;
    private static final int NEEDLE = 11;

    /** Colour 1 of the complex's palette. */
    private int needleColour = 0xffffffff;

    /** Tucked under the automap until the status panel places it. */
    private final Layer layer = new Layer(W, H).place(Layer.SCREEN_W - W - 3, 70, W, H);
    private final int[] argb = layer.argb();
    private int lastAngle = -1;

    Layer layer() {
        return layer;
    }

    /** The complex's colour 1, which the needle is drawn in. */
    void setColour(int argb) {
        needleColour = argb;
        lastAngle = -1;
    }

    void update(GameState game) {
        if (game.angle == lastAngle) {
            return;
        }
        lastAngle = game.angle;
        paint(game.angle);
        layer.changed();
    }

    private void paint(int angle) {
        java.util.Arrays.fill(argb, 0);

        // sv_rotate(0, -11) at the player's angle, with screen Y growing downward
        double a = angle * 2.0 * Math.PI / 512.0;
        int tipX = CENTRE_X + (int) Math.round(-NEEDLE * Math.cos(a));
        int tipY = CENTRE_Y + (int) Math.round(-NEEDLE * Math.sin(a));
        line(CENTRE_X, CENTRE_Y, tipX, tipY, needleColour);
    }

    /** The engine draws the needle with its own Bresenham; any straight line will do here. */
    private void line(int x0, int y0, int x1, int y1, int colour) {
        int dx = Math.abs(x1 - x0), sx = x0 < x1 ? 1 : -1;
        int dy = -Math.abs(y1 - y0), sy = y0 < y1 ? 1 : -1;
        int err = dx + dy;
        while (true) {
            if (x0 >= 0 && x0 < W && y0 >= 0 && y0 < H) {
                argb[y0 * W + x0] = colour;
            }
            if (x0 == x1 && y0 == y1) {
                return;
            }
            int e2 = 2 * err;
            if (e2 >= dy) {
                err += dy;
                x0 += sx;
            }
            if (e2 <= dx) {
                err += dx;
                y0 += sy;
            }
        }
    }
}
