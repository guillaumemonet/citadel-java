package fr.eloane.citadel.game;

import java.util.HashMap;
import java.util.Map;

import fr.eloane.citadel.core.DataSource;
import fr.eloane.citadel.core.ProModule;
import fr.eloane.kit.audio.Module;
import fr.eloane.kit.audio.Paula;
import fr.eloane.kit.audio.ProTracker;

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
 * The replayer is ProTracker 2's, called once a VBLANK, so each ".pro" module is turned back into
 * a ProTracker module ({@link ProModule#toMod}) and played by the kit's {@link ProTracker} in its
 * VBLANK mode, on the four voices of the chip; {@code mt_NextPosition} wraps the song position at
 * the song length, so the song loops as on the Amiga.
 */
final class Music {

    static final String MAIN = "INTRO/MODS/mod.aconcagua.pro";
    static final String MAP = "INTRO/MODS/mod.brief1.pro";
    static final String END_OF_LEVEL = "INTRO/MODS/mod.MiedzyEtapy.pro";
    static final String DEATH = "INTRO/STORE/mod.death.pro";
    static final String GOOD_END = "INTRO/MODS/mod.dirranbandi.pro";

    private final Paula paula;
    private final DataSource data;
    /** Each song read and converted once. */
    private final Map<String, Module> modules = new HashMap<String, Module>();
    private ProTracker playing;

    Music(GameSound sound, DataSource data) {
        this.paula = sound.paula();
        this.data = data;
    }

    /** mt_init: starts a song from its first position. Game thread only. */
    void play(String path) {
        stop();
        Module module = modules.get(path);
        if (module == null) {
            try {
                module = Module.read(ProModule.read(data.read(path)).toMod());
            } catch (Exception e) {
                System.out.println("cannot play " + path + ": " + e.getMessage());
                return;
            }
            modules.put(path, module);
        }
        synchronized (paula) {
            paula.filter(false);
            playing = new ProTracker(module, paula).vblank(true);
            playing.start();
        }
    }

    /** mt_end: the replayer stops and the four voices are cut. */
    void stop() {
        if (playing != null) {
            playing.stop();
            playing = null;
        }
    }
}
