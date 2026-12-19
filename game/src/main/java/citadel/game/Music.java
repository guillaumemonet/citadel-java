package citadel.game;

import java.util.HashMap;
import java.util.Map;

import citadel.core.DataSource;
import citadel.core.ProModule;
import citadel.core.ProTrackerPlayer;

/**
 * The music, which the original plays from its level 3 interrupt ({@code bsr mt_music} in every
 * NewLev3 of SERVER and Death14).
 *
 * <ul>
 * <li>{@link #MAIN}, mod.aconcagua, from {@code s}'s {@code mt_init} until LoadFirstData's
 *     {@code mt_end}: the hangar, its menus and the credits;</li>
 * <li>{@link #MAP}, mod.brief1, MAPA's ({@code MUSname "DF0:MOD"});</li>
 * <li>{@link #END_OF_LEVEL}, mod.MiedzyEtapy, ENDLEVEL_PART's;</li>
 * <li>{@link #DEATH}, mod.death, inside the death sequence DET;</li>
 * <li>{@link #GOOD_END}, mod.dirranbandi, END_PART2's.</li>
 * </ul>
 * The engine has none: play is silent but for the effects.
 *
 * As in the author's Breathless port, a song is rendered whole on a worker thread and then
 * looped; {@code mt_music} wraps the song position at the song length, so a loop is what the
 * Amiga plays too. Rendered songs are kept.
 */
final class Music {

    static final String MAIN = "INTRO/MODS/mod.aconcagua.pro";
    static final String MAP = "INTRO/MODS/mod.brief1.pro";
    static final String END_OF_LEVEL = "INTRO/MODS/mod.MiedzyEtapy.pro";
    static final String DEATH = "INTRO/STORE/mod.death.pro";
    static final String GOOD_END = "INTRO/MODS/mod.dirranbandi.pro";

    private static final int RATE = 22050;
    private static final int MAX_SECONDS = 600;
    private static final float VOLUME = 0.6f;

    private final Mixer mixer;
    private final DataSource data;
    private final java.util.function.Consumer<Runnable> onGameThread;
    private final Map<String, short[]> rendered = new HashMap<String, short[]>();
    private Mixer.Voice playing;
    private volatile String wanted;

    Music(Mixer mixer, DataSource data, java.util.function.Consumer<Runnable> onGameThread) {
        this.mixer = mixer;
        this.data = data;
        this.onGameThread = onGameThread;
    }

    /** mt_init: starts a song from its first position. Game thread only. */
    void play(String path) {
        stop();
        wanted = path;
        short[] pcm;
        synchronized (rendered) {
            pcm = rendered.get(path);
        }
        if (pcm != null) {
            start(pcm);
            return;
        }
        Thread worker = new Thread(() -> {
            short[] out;
            try {
                out = ProTrackerPlayer.render(ProModule.read(data.read(path)), RATE, MAX_SECONDS);
            } catch (Exception e) {
                System.out.println("cannot play " + path + ": " + e.getMessage());
                return;
            }
            synchronized (rendered) {
                rendered.put(path, out);
            }
            onGameThread.accept(() -> {
                if (path.equals(wanted) && playing == null) {
                    start(out);
                }
            });
        }, "music");
        worker.setDaemon(true);
        worker.start();
    }

    /** mt_end. */
    void stop() {
        wanted = null;
        if (playing != null) {
            mixer.stop(playing);
            playing = null;
        }
    }

    private void start(short[] pcm) {
        if (pcm.length == 0) {
            return;
        }
        playing = mixer.music(pcm, RATE).loop(true).volume(VOLUME);
        mixer.play(playing);
    }
}
