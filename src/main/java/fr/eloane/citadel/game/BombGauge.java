package fr.eloane.citadel.game;

import fr.eloane.citadel.core.BombGfx;

/**
 * The warhead gauge DrawBomb paints.
 *
 * sv_Glowica starts at 0 and ti_Head takes 2 off it for each warhead section picked up, down to
 * -12; DrawBomb turns that into one of six stages and blits a 48 by 31 picture. Until the first
 * section is in hand it takes the {@code beq.s db_1} at the top instead, "only clear": for all
 * 31 rows and five planes it keeps the first word's top four bits and the third word's bottom
 * four and zeroes the rest, so x 4 to 43 of the gauge goes to colour 0 and the panel artwork's
 * empty socket is blanked out.
 *
 * The stages themselves are a circuit board filling up with components, ending in the finished
 * casing. They come from Store/Bomba.rawb, decoded in {@link Assets}; see {@link BombGfx}.
 */
final class BombGauge {

    private final Assets assets;
    private final Layer layer = new Layer(BombGfx.WIDTH, BombGfx.HEIGHT);
    private int shown = Integer.MIN_VALUE;
    private int shownComplex = -1;

    BombGauge(Assets assets) {
        this.assets = assets;
        layer.visible = false;
    }

    Layer layer() {
        return layer;
    }

    /** False while there is nothing to show, so the HUD leaves the layer hidden. */
    boolean hasPicture() {
        return hasPicture;
    }

    private boolean hasPicture;

    void update(fr.eloane.citadel.core.GameState game, int complex) {
        int stage = BombGfx.stageFor(game.inventory.warhead);
        if (stage == shown && complex == shownComplex) {
            return;
        }
        shown = stage;
        shownComplex = complex;
        if (stage < 0) {
            // db_1: x 4 to 43 in colour 0, the four pixels either side left alone
            int colour;
            try {
                colour = assets.panelColour(complex, 0);
            } catch (java.io.IOException e) {
                colour = 0xff000000;
            }
            int[] argb = new int[BombGfx.WIDTH * BombGfx.HEIGHT];
            for (int y = 0; y < BombGfx.HEIGHT; y++) {
                for (int x = 4; x < BombGfx.WIDTH - 4; x++) {
                    argb[y * BombGfx.WIDTH + x] = colour;
                }
            }
            show(new Assets.Sprite(BombGfx.WIDTH, BombGfx.HEIGHT, argb));
            return;
        }
        if (!assets.exists(complex, "bomb", stage)) {
            hasPicture = false;
            return;
        }
        show(assets.sprite(complex, "bomb", stage));
    }

    private void show(Assets.Sprite sprite) {
        layer.set(sprite.width, sprite.height, sprite.argb);
        hasPicture = true;
    }
}
