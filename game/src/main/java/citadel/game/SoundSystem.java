package citadel.game;

import java.util.List;

import citadel.core.GameState;
import citadel.core.Level;
import citadel.core.SoundTable;

/**
 * Plays the sound effects, straight out of the sample bank ST.DAT.
 *
 * The rules queue {@link GameState.SoundEvent}s and this drains them once a frame, so nothing in
 * {@code core} has to know about an audio engine.
 *
 * The original mixes four Paula voices and scales volume with distance in Sound_Distance. Here
 * {@link Mixer} does the mixing; a sound from somewhere in the level falls off with distance the
 * way an OpenAL source does (inverse, clamped between one cell and {@link #MAX_DISTANCE}) and is
 * panned to the side it comes from, and everything else plays flat.
 */
final class SoundSystem {

    /** The distance past which a sound gets no quieter, roughly matching Sound_Distance. */
    private static final float MAX_DISTANCE = 12f;

    private final Mixer mixer;
    /** Each effect, cut out of the bank once; voices share them. */
    private final byte[][] samples = new byte[SoundTable.ALL.length][];
    private final byte[] bank;

    SoundSystem(Mixer mixer, Assets assets) {
        this.mixer = mixer;
        byte[] b = null;
        try {
            b = SoundTable.samples(assets.data().read("GAME/Store/ST.DAT"));
        } catch (Exception e) {
            System.out.println("cannot read the sample bank, running silent: " + e.getMessage());
        }
        this.bank = b;
    }

    /** One effect, Paula's signed 8 bit; null when the bank is short of it. */
    private byte[] sample(int index) {
        if (samples[index] == null) {
            SoundTable.Sfx s = SoundTable.ALL[index];
            if (s.offset + s.length > bank.length) {
                return null;
            }
            samples[index] = java.util.Arrays.copyOfRange(bank, s.offset, s.offset + s.length);
        }
        return samples[index];
    }

    /** Plays everything the last update queued. */
    void serve(GameState game) {
        List<GameState.SoundEvent> events = game.drainSounds();
        if (bank == null) {
            return;
        }
        for (GameState.SoundEvent e : events) {
            play(e, game);
        }
        serveFireLoop(game.fireLoopVolume());
    }

    /** Stops whatever the level left playing. */
    void stop() {
        if (fireLoop != null) {
            mixer.stop(fireLoop);
        }
    }

    /** The burning enemy's sample, looping on its own voice like Paula channel 2. */
    private Mixer.Voice fireLoop;

    /**
     * eh_Burning starts the fire sample looping and me_burning sets its volume every pass from
     * Sound_Distance2; the owner's death stops it. Paula's volume is linear in 0..64, and so is
     * the gain here; the distance is already in the volume, so it plays flat.
     */
    private void serveFireLoop(int volume) {
        if (volume < 0) {
            if (fireLoop != null && fireLoop.playing()) {
                mixer.stop(fireLoop);
            }
            return;
        }
        if (fireLoop == null) {
            byte[] s = sample(SoundTable.FIRE_LOOP);
            if (s == null) {
                return;
            }
            fireLoop = mixer.sample(s, SoundTable.ALL[SoundTable.FIRE_LOOP].sampleRate()).loop(true);
        }
        fireLoop.volume(volume / 64f);
        if (!fireLoop.playing()) {
            mixer.play(fireLoop);
        }
    }

    private void play(GameState.SoundEvent e, GameState game) {
        if (e.index < 0 || e.index >= SoundTable.ALL.length) {
            return;
        }
        byte[] s = sample(e.index);
        if (s == null) {
            return;
        }
        Mixer.Voice v = mixer.sample(s, SoundTable.ALL[e.index].sampleRate());
        if (e.positional) {
            float dx = (e.worldX - game.posX) / (float) Level.CELL_UNITS;
            float dz = (e.worldY - game.posY) / (float) Level.CELL_UNITS;
            float distance = (float) Math.hypot(dx, dz);
            v.volume(1f / Math.max(1f, Math.min(MAX_DISTANCE, distance)));
            if (distance > 0.01f) {
                // the view's right hand is (-forward z, forward x), as in LevelView's camera
                float fx = (float) GameState.forwardX(game.angle);
                float fz = (float) GameState.forwardY(game.angle);
                v.pan((dx * -fz + dz * fx) / distance * 0.8f);
            }
        }
        mixer.play(v);
    }
}
