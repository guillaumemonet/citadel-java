package fr.eloane.citadel.android;

import android.view.KeyEvent;
import fr.eloane.citadel.core.disk.GameDisks;
import fr.eloane.citadel.game.CitadelGame;
import fr.eloane.citadel.game.GameSound;
import fr.eloane.kit.adf.Adf;
import fr.eloane.kit.audio.android.AndroidAudio;
import fr.eloane.kit.data.DiskSet;
import fr.eloane.kit.display.Button;
import fr.eloane.kit.display.Game;
import fr.eloane.kit.display.Geometry;
import fr.eloane.kit.display.TouchKey;
import fr.eloane.kit.display.android.GameScreen;
import fr.eloane.kit.display.android.PadInput;
import fr.eloane.kit.launcher.android.PortDisks;
import java.util.ArrayList;
import java.util.List;

/**
 * The game on Android, in the kit's shared game activity: the disks were found before by the
 * studio's launcher (PortLauncherActivity); the kit gives the OpenGL ES screen, the renderings,
 * the touch pad, the gamepads and the "Options" screen.
 *
 * <p>Touch pad, made for a game seen from the eyes: the cross (or the stick) on the left walks
 * forwards and backwards and turns; on the right FIRE, USE (doors, lifts, switches) and the two
 * side steps; at the top MAP and PAUSE on the left, WEAPON (the next gun held) and ESC on the
 * right. They are the buttons {@link CitadelGame} reads from the kit's pad, as a gamepad's.
 */
public final class GameActivity extends fr.eloane.kit.display.android.GameActivity<CitadelGame> {

    /** The disks of config_adf.json the game cannot do without (disk2 holds only the intro). */
    private static final String[] DISKS = {"disk1", "disk3", "disk4", "disk5"};

    private GameSound sound;
    private CitadelGame citadel;

    @Override
    protected boolean ready(DiskSet disks) {
        for (String id : DISKS) {
            if (disks.disk(id).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** Reads the disks and builds the game, away from the screen's thread: it decodes a lot. */
    @Override
    protected CitadelGame prepare(DiskSet disks, Progress progress) throws Exception {
        List<Adf> images = new ArrayList<>();
        for (DiskSet.Disk disk : disks.disks()) {
            images.add(disk.adf());
        }
        GameDisks data = GameDisks.of(images, "the disks found by the launcher");
        GameSound out = new GameSound(AndroidAudio.open());
        synchronized (this) {
            sound = out;
        }
        return new CitadelGame(data, null, out, PortDisks.saves(this), this::quit);
    }

    @Override
    protected Game game(CitadelGame prepared) {
        citadel = prepared;
        return prepared;
    }

    @Override
    protected Geometry geometry() {
        return new Geometry(CitadelGame.WIDTH, CitadelGame.HEIGHT, 1);
    }

    @Override
    protected List<TouchKey> touchKeys() {
        return List.of(
                TouchKey.action(Button.FIRE, getString(R.string.key_fire)),
                TouchKey.action(Button.FIRE2, getString(R.string.key_use)),
                TouchKey.action(Button.R, getString(R.string.key_step_right)),
                TouchKey.action(Button.L, getString(R.string.key_step_left)),
                TouchKey.top(Button.Y, getString(R.string.key_map), TouchKey.Place.TOP_LEFT),
                TouchKey.top(Button.SELECT, getString(R.string.key_pause), TouchKey.Place.TOP_LEFT),
                TouchKey.top(Button.START, getString(R.string.key_escape), TouchKey.Place.TOP_RIGHT),
                TouchKey.top(Button.X, getString(R.string.key_weapon), TouchKey.Place.TOP_RIGHT));
    }

    /**
     * A physical keyboard: the arrows walk and turn (the kit's), Ctrl fires, E and Space use,
     * A and D step aside, Tab or M the map, P pauses, Escape leaves, Q the next weapon.
     */
    @Override
    protected void bindKeys(PadInput input) {
        input.bind(KeyEvent.KEYCODE_CTRL_LEFT, Button.FIRE).bind(KeyEvent.KEYCODE_CTRL_RIGHT, Button.FIRE)
                .bind(KeyEvent.KEYCODE_E, Button.FIRE2).bind(KeyEvent.KEYCODE_SPACE, Button.FIRE2)
                .bind(KeyEvent.KEYCODE_ENTER, Button.FIRE2)
                .bind(KeyEvent.KEYCODE_W, Button.UP).bind(KeyEvent.KEYCODE_S, Button.DOWN)
                .bind(KeyEvent.KEYCODE_A, Button.L).bind(KeyEvent.KEYCODE_D, Button.R)
                .bind(KeyEvent.KEYCODE_TAB, Button.Y).bind(KeyEvent.KEYCODE_M, Button.Y)
                .bind(KeyEvent.KEYCODE_P, Button.SELECT).bind(KeyEvent.KEYCODE_ESCAPE, Button.START)
                .bind(KeyEvent.KEYCODE_Q, Button.X);
    }

    @Override
    protected void started(GameScreen screen) {
        citadel.settings(screen.settings());
    }

    /**
     * Back: during a level, the game's ESC, which leaves it for the hangar; elsewhere the kit's
     * way (closes the "Options" screen when it is open, otherwise asks before quitting). The
     * gesture comes here because the manifest turns down {@code enableOnBackInvokedCallback}.
     */
    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        GameScreen screen = screen();
        if (screen != null && citadel != null && !screen.optionsOpen() && citadel.scene()) {
            screen.queue(() -> {
                citadel.action("escape", true);
                citadel.action("escape", false);
            });
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();                     // closes the game: music and effects stop
        synchronized (this) {
            if (sound != null) {
                sound.close();
                sound = null;
            }
        }
    }
}
