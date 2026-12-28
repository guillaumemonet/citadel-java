package fr.eloane.citadel.game;

/**
 * p_FadeColors: the screen goes to black in seventeen steps, two VBLANK frames apart.
 *
 * Each step multiplies every four bit palette component by {@code d0 / 16} with d0 counting down
 * from 16, which is the same thing as blending the whole picture towards black — so one black
 * plate whose alpha climbs in the same seventeen steps is exact, not an approximation.
 */
final class Fade {

    /** {@code move #16,d0} down to and including zero. */
    static final int STEPS = 17;
    /** The two VBLANKs at the end of p_SetC. */
    static final int FRAMES_PER_STEP = 2;

    private final Layer layer = new Layer(1, 1).cover();
    private int step = -1;
    private float frames;

    Fade() {
        layer.visible = false;
    }

    Layer layer() {
        return layer;
    }

    boolean isRunning() {
        return step >= 0 && step < STEPS;
    }

    boolean isDone() {
        return step >= STEPS;
    }

    void start() {
        step = 0;
        frames = 0f;
        apply();
        layer.visible = true;
    }

    /** Takes the plate off and resets, for when the next screen is ready. */
    void clear() {
        step = -1;
        layer.visible = false;
    }

    void update(float tpf) {
        if (!isRunning()) {
            return;
        }
        frames += tpf * fr.eloane.citadel.core.GameState.FRAMES_PER_SECOND;
        while (frames >= FRAMES_PER_STEP && isRunning()) {
            frames -= FRAMES_PER_STEP;
            step++;
            apply();
        }
    }

    /** The plate is one pixel, so the step is just its alpha. */
    private void apply() {
        float alpha = Math.min(1f, step / (float) (STEPS - 1));
        layer.argb()[0] = Math.round(alpha * 255f) << 24;
        layer.changed();
    }
}
