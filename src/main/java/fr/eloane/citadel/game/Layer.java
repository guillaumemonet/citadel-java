package fr.eloane.citadel.game;

/**
 * A picture laid over the view: the status panel, the automap, the blood, the fade.
 *
 * It is placed in the original's 320 by 200 screen, y counting down from the top, whatever size
 * the view is drawn at; {@link LevelView} scales it to the picture. The pixels are ARGB, row
 * major from the top. A widget that changes them calls {@link #changed()} so the texture is sent
 * again.
 */
final class Layer {

    /** The screen the layers are placed in. */
    static final int SCREEN_W = 320;
    static final int SCREEN_H = 200;

    private int width;
    private int height;
    private int[] argb;
    private int revision;

    float x;
    float y;
    float w;
    float h;
    boolean visible = true;

    Layer(int width, int height) {
        set(width, height, new int[width * height]);
        w = width;
        h = height;
    }

    int width() {
        return width;
    }

    int height() {
        return height;
    }

    /** The pixels, for a widget to paint into; call {@link #changed()} after. */
    int[] argb() {
        return argb;
    }

    /** Swaps in other pixels, possibly of another size. */
    void set(int width, int height, int[] argb) {
        this.width = width;
        this.height = height;
        this.argb = argb;
        revision++;
    }

    void changed() {
        revision++;
    }

    int revision() {
        return revision;
    }

    Layer place(float x, float y, float w, float h) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        return this;
    }

    /** The whole screen. */
    Layer cover() {
        return place(0, 0, SCREEN_W, SCREEN_H);
    }
}
