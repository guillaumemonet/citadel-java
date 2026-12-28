package fr.eloane.citadel.game;

import fr.eloane.citadel.core.Heart;

/**
 * The heart monitor DRAW_HEART paints, which is also the exhaustion gauge.
 *
 * The original restores a 5 byte by 12 row patch of one bitplane, then walks 29 entries of the
 * sc_PosTab2 ring drawing one vertical run per column. The {@code bset/bset/bclr/bclr/bset}
 * pattern over five interleaved bitplanes picks out index 19, which every palette holds as the
 * same green.
 *
 * The faster the trace repeats, the more winded the player is — see {@link Heart}.
 */
final class HeartMonitor {

    private static final int W = Heart.WIDTH;
    private static final int H = Heart.HEIGHT;

    private static final int BACKDROP = 0xa0101018;
    /** Palette index 19, #00CC00, the colour the bitplane pattern spells out. */
    private static final int TRACE = 0xff00cc00;

    /** In the top left corner until the status panel places it. */
    private final Layer layer = new Layer(W, H).place(3, 3, W, H);
    private final int[] argb = layer.argb();

    Layer layer() {
        return layer;
    }

    void update(fr.eloane.citadel.core.GameState game) {
        java.util.Arrays.fill(argb, BACKDROP);
        for (int[] column : game.heart.trace()) {
            int x = column[0];
            for (int i = 0; i < column[2]; i++) {
                int y = column[1] + i;
                if (x >= 0 && x < W && y >= 0 && y < H) {
                    argb[y * W + x] = TRACE;
                }
            }
        }

        layer.changed();
    }
}
