package fr.eloane.citadel.game;

import java.util.Random;

/**
 * The interference burst from sv_MAKE_SZUM — "szum" is Polish for static.
 *
 * The routine runs 81 times over the 128 row view. Each pass pulls two words out of Amiga ROM,
 * exclusive-ors them down to a row number in 0..127 via {@code andi #$7f}, looks that row up in
 * sv_ScrOffTab and fills it the whole way across with the byte $88.
 *
 * $88 is a colour index, not a dither: the ConvBits macro rolls bit 7 into bitplane 0 and bit 3
 * into bitplane 4, so a byte with just those two bits set is index 1 + 16 = 17, which every
 * complex palette has as the same pale blue #9999DD. So this is 81 solid lines, drawn with
 * repetition, which covers a little over half the view.
 *
 * Because the rows are solid and full width the whole effect fits in a layer one pixel wide,
 * stretched across the screen; 81 draws into 128 rows is cheap enough to redo on every burst.
 */
final class Interference {

    /** sv_ViewHeigth, and the size of sv_ScrOffTab: 128 rows. */
    private static final int ROWS = 128;
    /** {@code moveq #80,d0} then dbf, so 81 rows are hit. */
    private static final int STREAKS = 81;
    /** Palette index 17, a fixed engine colour identical in all eight complexes. */
    private static final int COLOUR = 0xff9999dd;

    private final Layer layer = new Layer(1, ROWS).cover();
    private final Random rnd = new Random();
    private int shownFrame = -1;

    Interference() {
        layer.visible = false;
    }

    Layer layer() {
        return layer;
    }

    /**
     * Shows or hides the burst. The engine re-reads ROM every pass it draws, so the rows differ
     * from one pass to the next; {@code frame} changing is the signal to re-roll them.
     */
    void update(boolean active, int frame) {
        if (!active) {
            shownFrame = -1;
            layer.visible = false;
            return;
        }
        if (frame != shownFrame) {
            shownFrame = frame;
            roll();
        }
        layer.visible = true;
    }

    private void roll() {
        int[] px = layer.argb();
        java.util.Arrays.fill(px, 0);
        for (int i = 0; i < STREAKS; i++) {
            // rows are picked with repetition, exactly as the exclusive-or of two ROM words is
            px[rnd.nextInt(ROWS)] = COLOUR;
        }
        layer.changed();
    }
}
