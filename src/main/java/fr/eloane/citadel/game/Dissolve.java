package fr.eloane.citadel.game;

import fr.eloane.citadel.core.ChaosTable;

/**
 * The TELEPORT transition: the view the player is leaving breaks up into the one they arrive in.
 *
 * The original has both frames in hand — the new view is already drawn into the hidden buffer —
 * and copies it into the shown one four pixels and two rows at a time, in the order
 * {@code Store/CHAOSTAC.DAT} gives, 160 cells a frame for 32 VBLANK frames. Since that file is a
 * permutation of 0..1023 and each entry is reused at five offsets 1024 apart, the 80 by 64 grid
 * of cells is covered exactly once and the dissolve finishes clean.
 *
 * Here the new view is simply what the scene renders, so what is needed is the *old* one, held
 * still on top and eaten away. {@link LevelView} keeps the frame drawn while this is
 * {@linkplain #arm armed} — before the camera moves, which is why {@link CitadelGame} holds the
 * camera back until it has — and lays it over the live view through {@link #mask()}, one cell of
 * the grid to a pixel.
 *
 * Leaving a level runs the same routine into nothing: EndLevel first clears the window in the
 * hidden screen ({@code .Clrscr}, or the window background from {@code sv_WindowSav}), then
 * calls TELEPORT, so the view breaks up into black before {@code p_FadeColors}. For that the
 * held frame is eaten away over a black plate instead of the live scene
 * ({@link #startIntoBlack}).
 */
final class Dissolve {

    private final ChaosTable chaos;

    /** True until the view has kept a frame. */
    private boolean arming;
    /** Set once a frame is held, so the game knows it can start playing the dissolve. */
    private boolean captured;

    /** One pixel a cell: opaque where the held frame still shows, clear where it is gone. */
    private final int[] mask = new int[ChaosTable.COLUMNS * ChaosTable.ROW_PAIRS];
    private int maskRevision;

    private boolean running;
    /** The black plate under the held frame, for leaving a level. */
    private boolean backdrop;
    private int frame;
    private float vblanks;

    Dissolve(ChaosTable chaos) {
        this.chaos = chaos;
    }

    /** Asks for the next frame drawn to be kept. */
    void arm() {
        arming = true;
        captured = false;
    }

    /** True while the view should keep the frame it draws. */
    boolean wantsCapture() {
        return arming;
    }

    /** The view kept a frame. */
    void captured() {
        arming = false;
        captured = true;
    }

    boolean isCaptured() {
        return captured;
    }

    boolean isRunning() {
        return running;
    }

    boolean hasBackdrop() {
        return backdrop;
    }

    int[] mask() {
        return mask;
    }

    int maskRevision() {
        return maskRevision;
    }

    /** Puts the held frame on screen and starts eating it away. */
    void start() {
        if (!captured) {
            return;
        }
        running = true;
        frame = 0;
        vblanks = 0f;
        java.util.Arrays.fill(mask, 0xffffffff);
        maskRevision++;
    }

    /** EndLevel's TELEPORT: the view dissolves into an empty window. */
    void startIntoBlack() {
        if (!captured) {
            return;
        }
        backdrop = true;
        start();
    }

    /** Takes the black plate away again, once the next level is up. */
    void clearBackdrop() {
        backdrop = false;
    }

    /**
     * Advances the dissolve on the VBLANK clock, since {@code te_LOOP} waits for one per frame.
     * Does nothing once every cell has been revealed.
     */
    void update(float tpf) {
        if (!running) {
            return;
        }
        vblanks += tpf * fr.eloane.citadel.core.GameState.FRAMES_PER_SECOND;
        while (vblanks >= 1f && running) {
            vblanks -= 1f;
            reveal(frame++);
            if (frame >= ChaosTable.FRAMES) {
                running = false;
                captured = false;
            }
        }
    }

    /** Punches one frame's worth of cells out of the held image, so the live view shows through. */
    private void reveal(int f) {
        for (int[] cell : chaos.frame(f)) {
            // the engine counts rows from the top, and so does the mask
            mask[cell[1] * ChaosTable.COLUMNS + cell[0]] = 0;
        }
        maskRevision++;
    }
}
