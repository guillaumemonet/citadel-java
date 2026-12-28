package fr.eloane.citadel.game;

import fr.eloane.kit.audio.Mixer;
import fr.eloane.kit.audio.Paula;
import fr.eloane.kit.audio.Speaker;

/**
 * The game's sound on the studio kit's sound chip ({@link Paula}): the music replayer and the
 * sound effects drive its four voices, as SERVER's {@code mt_music} and the engine's
 * {@code play_sound} drive the Amiga's, and the kit's {@link Speaker} sends them to the computer
 * or the phone after each step of the game ({@link #step}), so that sound and picture stay
 * together.
 */
public final class GameSound {

    private final Speaker speaker;
    private final Paula paula;

    /** The sound sent to this output, whose mixer holds the chip. */
    public GameSound(Speaker speaker) {
        this(speaker, speaker.mixer().paula());
    }

    private GameSound(Speaker speaker, Paula paula) {
        this.speaker = speaker;
        this.paula = paula;
        // mt_init sets bit 1 of $bfe001: the LED filter starts off
        paula.filter(false);
    }

    /** A chip nobody listens to: the tests, and machines without sound. */
    public static GameSound silent() {
        return new GameSound(null, new Paula(Mixer.RATE));
    }

    /** The four voices. */
    Paula paula() {
        return paula;
    }

    /** After each step of the game: the sound of that step goes to the output. */
    public void step() {
        if (speaker != null) {
            speaker.step();
        }
    }

    /** The real pace of the steps, about 50 a second. */
    public void pace(double stepsPerSecond) {
        if (speaker != null) {
            speaker.pace(stepsPerSecond);
        }
    }

    /** Silence while the game waits (window minimised, Options open, application in the background). */
    public void pause(boolean on) {
        if (speaker != null) {
            speaker.pause(on);
        }
    }

    public void close() {
        paula.stopAll();
        if (speaker != null) {
            speaker.close();
        }
    }
}
