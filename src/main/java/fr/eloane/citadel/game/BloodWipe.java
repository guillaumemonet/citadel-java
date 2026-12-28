package fr.eloane.citadel.game;

import fr.eloane.citadel.core.DeathWipe;

/**
 * sv_Death drawn: blood runs down the view in colour 10, three VBLANK frames to a pass.
 *
 * The model is in {@link DeathWipe}; this is one layer the width of the original's 320 columns,
 * over the whole screen, with each column filled down to its own running height.
 */
final class BloodWipe {

    private final DeathWipe wipe = new DeathWipe();
    private final Layer layer = new Layer(DeathWipe.COLUMNS, DeathWipe.ROWS).cover();
    private float frames;
    private boolean running;

    BloodWipe() {
        layer.visible = false;
    }

    Layer layer() {
        return layer;
    }

    boolean isRunning() {
        return running;
    }

    boolean isDone() {
        return wipe.isDone();
    }

    void start() {
        running = true;
        frames = 0f;
        layer.visible = true;
    }

    void clear() {
        running = false;
        layer.visible = false;
    }

    void update(float tpf) {
        if (!running || wipe.isDone()) {
            return;
        }
        frames += tpf * fr.eloane.citadel.core.GameState.FRAMES_PER_SECOND;
        boolean changed = false;
        while (frames >= DeathWipe.FRAMES_PER_PASS && !wipe.isDone()) {
            frames -= DeathWipe.FRAMES_PER_PASS;
            changed |= wipe.step();
        }
        if (changed) {
            paint();
        }
    }

    private void paint() {
        int[] px = layer.argb();
        for (int x = 0; x < DeathWipe.COLUMNS; x++) {
            int h = wipe.height(x);
            for (int y = 0; y < h; y++) {
                // the blood comes down from the top
                px[y * DeathWipe.COLUMNS + x] = 0xff000000 | DeathWipe.COLOUR;
            }
        }
        layer.changed();
    }
}
