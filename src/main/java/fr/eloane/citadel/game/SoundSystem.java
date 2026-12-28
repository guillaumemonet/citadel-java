package fr.eloane.citadel.game;

import java.util.List;

import fr.eloane.citadel.core.GameState;
import fr.eloane.citadel.core.SoundTable;
import fr.eloane.kit.audio.Paula;

/**
 * Plays the sound effects, straight out of the sample bank ST.DAT, on the chip's four voices the
 * way the engine's {@code play_sound} does.
 *
 * The rules queue {@link GameState.SoundEvent}s and this drains them once a frame, so nothing in
 * {@code core} has to know about an audio engine. The engine's {@code SOUND} macros name a voice
 * and a volume for every call ({@code SOUND sample,voice,volume}); the positional ones work the
 * volume out of the distance instead ({@code SOUND2}: Sound_Distance on voice 2, {@code SOUND3}
 * and {@code SOUND4}: Sound_Distance2 and Sound_Distance3 on voice 4) and play nothing when it
 * comes out at zero. {@code play_sound} then starts, once, the last sample each voice was given
 * that frame. So:
 * <ul>
 * <li>voice 1, the player's own sounds: weapons, empty guns, pain, switches, cards, pick-ups,
 *     at 63, but for do_pikaj's warning beep at 50 and ti_weapon's pick-up at 55;</li>
 * <li>voice 2, ti_ammo's pick-up at 63, and the doors and explosions, by Sound_Distance;</li>
 * <li>voice 3, the burning enemy's loop (eh_Burning, me_burning);</li>
 * <li>voice 4, the enemies: their roars by Sound_Distance3, their weapons by Sound_Distance2.</li>
 * </ul>
 * The voices sit where Paula has them, 1 and 4 on the left, 2 and 3 on the right.
 */
final class SoundSystem {

    private static final int PLAYER = 0;
    private static final int WORLD = 1;
    private static final int FIRE = 2;
    private static final int ENEMY = 3;

    private final Paula paula;
    /** The unpacked bank, which every voice plays its samples out of. */
    private final byte[] bank;
    private boolean fireLoop;

    SoundSystem(GameSound sound, Assets assets) {
        this.paula = sound.paula();
        byte[] b = null;
        try {
            b = SoundTable.samples(assets.data().read("GAME/Store/ST.DAT"));
        } catch (Exception e) {
            System.out.println("cannot read the sample bank, running silent: " + e.getMessage());
        }
        this.bank = b;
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
        paula.stopAll();
        fireLoop = false;
    }

    private void play(GameState.SoundEvent e, GameState game) {
        if (e.index < 0 || e.index >= SoundTable.ALL.length) {
            return;
        }
        int voice;
        int volume;
        if (!e.positional) {
            voice = e.index == SoundTable.TAKE_AMMO ? WORLD : PLAYER;
            volume = e.index == SoundTable.BEEP ? 50 : e.index == SoundTable.TAKE_ITEM ? 55 : 63;
        } else if (e.index == SoundTable.EXPLODE || e.index == SoundTable.DOOR1
                || e.index == SoundTable.DOOR2 || e.index == SoundTable.DOOR3) {
            voice = WORLD;
            volume = distance(e, game, 10000);
        } else if (e.index >= SoundTable.ENEMY_ROAR_FIRST - 1
                && e.index < SoundTable.ENEMY_ROAR_FIRST + SoundTable.ENEMY_ROAR_COUNT) {
            voice = ENEMY;
            volume = distance(e, game, 7000);
        } else {
            voice = ENEMY;
            volume = distance(e, game, 8000);
        }
        if (volume == 0) {
            return;
        }
        SoundTable.Sfx s = SoundTable.ALL[e.index];
        if (s.offset + s.length > bank.length) {
            return;
        }
        paula.channel(voice).play(bank, s.offset, s.length, s.period, volume);
    }

    /**
     * Sound_Distance and its two neighbours: nothing from {@code range - 10} units on, otherwise
     * {@code 63 ^ (distance * 64 / range)}.
     */
    private static int distance(GameState.SoundEvent e, GameState game, int range) {
        long dx = e.worldX - game.posX;
        long dy = e.worldY - game.posY;
        long d = (long) Math.sqrt((double) (dx * dx + dy * dy));
        while (d * d > dx * dx + dy * dy) {
            d--;
        }
        if (d >= range - 10) {
            return 0;
        }
        return (int) ((d << 6) / range) ^ 63;
    }

    /**
     * eh_Burning starts the fire sample on voice 3, looping, at volume 0, and me_burning sets its
     * volume every pass from Sound_Distance2; the owner's death stops it.
     */
    private void serveFireLoop(int volume) {
        Paula.Channel c = paula.channel(FIRE);
        if (volume < 0) {
            if (fireLoop) {
                c.stop();
                fireLoop = false;
            }
            return;
        }
        if (!fireLoop) {
            SoundTable.Sfx s = SoundTable.ALL[SoundTable.FIRE_LOOP];
            if (s.offset + s.length > bank.length) {
                return;
            }
            c.play(bank, s.offset, s.length, s.period, 0).loop(bank, s.offset, s.length);
            fireLoop = true;
        }
        c.volume(volume);
    }
}
