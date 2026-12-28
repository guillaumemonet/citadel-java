package fr.eloane.citadel.game;

import fr.eloane.citadel.core.GameState;
import fr.eloane.citadel.core.Level;

/**
 * The automap, painted into a layer and shown in a corner of the screen.
 *
 * The engine keeps one bit per cell in sv_UserMap and reveals it in UpdateMap: the cell underfoot
 * plus every neighbour with no wall between, so a corridor fills in ahead of you. {@link GameState}
 * tracks the same thing; this just paints it.
 *
 * Only revealed cells are drawn, walls included, which is what makes it a map you earn rather than
 * a floor plan you are handed.
 */
final class Automap {

    /** Pixels per cell in the map picture. */
    private static final int SCALE = 4;
    private static final int SIZE = Level.GRID * SCALE;
    /** Side of the panel on the 320 by 200 screen, and its margin from the corner. */
    private static final float SIDE = 64f;
    private static final float MARGIN = 3f;

    private static final int FLOOR = 0x50404860;
    private static final int WALL = 0xffc0c0d0;
    private static final int DOOR = 0xff40c0f0;
    private static final int SWITCH = 0xffffc040;
    private static final int PLAYER = 0xff40ff40;

    private final Layer layer = new Layer(SIZE, SIZE)
            .place(Layer.SCREEN_W - SIDE - MARGIN, MARGIN, SIDE, SIDE);
    /** Hidden until the map key: ServeMap shows it, and holds the game meanwhile. */
    private boolean visible;
    private int lastCells = -1;

    Layer layer() {
        return layer;
    }

    boolean isVisible() {
        return visible;
    }

    void toggle() {
        visible = !visible;
    }

    /** Repaints only when the revealed set or the player's cell has changed. */
    void update(GameState game) {
        if (!visible) {
            return;
        }
        int signature = signatureOf(game);
        if (signature == lastCells) {
            return;
        }
        lastCells = signature;
        paint(game);
        layer.changed();
    }

    private static int signatureOf(GameState game) {
        // cheap change detector: how much is revealed, plus where the player stands
        int n = 0;
        for (int y = 0; y < Level.GRID; y++) {
            for (int x = 0; x < Level.GRID; x++) {
                if (game.isVisited(x, y)) {
                    n++;
                }
            }
        }
        return n * 65536 + game.cellX() * 256 + game.cellY();
    }

    private static final int BACKDROP = 0x90101018;

    private void paint(GameState game) {
        // A dim backdrop, so the map reads as a panel even before much of it is revealed.
        java.util.Arrays.fill(layer.argb(), BACKDROP);
        Level level = game.level;

        for (int y = 0; y < Level.GRID; y++) {
            for (int x = 0; x < Level.GRID; x++) {
                if (!game.isVisited(x, y)) {
                    continue;
                }
                // seen from above as the 3D world is laid out: x to the right, y (north) down,
                // so turning right in the view turns clockwise here
                int px = x * SCALE;
                int py = y * SCALE;
                fill(px, py, SCALE, SCALE, FLOOR);

                for (int d = 0; d < 4; d++) {
                    int tex = level.wallTexture(x, y, d);
                    if (tex == 0) {
                        continue;
                    }
                    int colour = level.doorState(x, y, d) != Level.DoorState.NONE ? DOOR
                            : level.isSwitch(x, y, d) ? SWITCH : WALL;
                    switch (d) {
                        case Level.NORTH_DIR: fill(px, py + SCALE - 1, SCALE, 1, colour); break;
                        case Level.SOUTH_DIR: fill(px, py, SCALE, 1, colour); break;
                        case Level.EAST_DIR:  fill(px + SCALE - 1, py, 1, SCALE, colour); break;
                        default:              fill(px, py, 1, SCALE, colour); break;
                    }
                }
            }
        }

        int px = game.cellX() * SCALE;
        int py = game.cellY() * SCALE;
        fill(px + 1, py + 1, SCALE - 2, SCALE - 2, PLAYER);
    }

    private void fill(int x, int y, int w, int h, int colour) {
        int[] argb = layer.argb();
        for (int j = y; j < y + h; j++) {
            if (j < 0 || j >= SIZE) {
                continue;
            }
            for (int i = x; i < x + w; i++) {
                if (i >= 0 && i < SIZE) {
                    argb[j * SIZE + i] = colour;
                }
            }
        }
    }
}
