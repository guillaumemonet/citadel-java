package fr.eloane.citadel.game;

import static org.lwjgl.glfw.GLFW.*;

import java.util.HashMap;
import java.util.Map;

import fr.eloane.citadel.core.disk.GameDisks;

import fr.eloane.kit.audio.desktop.DesktopAudio;
import fr.eloane.kit.display.Geometry;
import fr.eloane.kit.display.desktop.KitWindow;

/**
 * The game on a computer: the studio's launcher finds the disks, then the kit's window plays it.
 *
 * <pre>
 *   ./gradlew :game:run                      the front end
 *   ./gradlew :game:run --args=LEVEL05B      straight into a level, then on through the campaign
 * </pre>
 *
 * The keys are where the jMonkeyEngine version had them, by position on the keyboard; F10 to F12
 * are the kit's (resolution of the 3D, full screen, rendering), and a gamepad works as well.
 */
public final class Main {

    private Main() {
    }

    /**
     * Each key and the action it stands for, by its place on the keyboard as jME's mappings had
     * them: W, A, S and D are Z, Q, S and D on an AZERTY keyboard. The map goes by the letter
     * printed on the key instead (below), and Z by its place, like the Amiga's raw key code.
     */
    private static final Map<Integer, String> KEYS = new HashMap<>();

    static {
        KEYS.put(GLFW_KEY_W, "fwd");
        KEYS.put(GLFW_KEY_UP, "fwd");
        KEYS.put(GLFW_KEY_S, "back");
        KEYS.put(GLFW_KEY_DOWN, "back");
        KEYS.put(GLFW_KEY_A, "left");
        KEYS.put(GLFW_KEY_D, "right");
        KEYS.put(GLFW_KEY_LEFT, "turnL");
        KEYS.put(GLFW_KEY_RIGHT, "turnR");
        KEYS.put(GLFW_KEY_E, "use");
        KEYS.put(GLFW_KEY_SPACE, "space");
        KEYS.put(GLFW_KEY_LEFT_CONTROL, "fire");
        KEYS.put(GLFW_KEY_RIGHT_CONTROL, "fire");
        KEYS.put(GLFW_KEY_TAB, "map");
        KEYS.put(GLFW_KEY_P, "pause");
        KEYS.put(GLFW_KEY_ESCAPE, "escape");
        KEYS.put(GLFW_KEY_F5, "save");
        KEYS.put(GLFW_KEY_F9, "load");
        KEYS.put(GLFW_KEY_ENTER, "confirm");
        KEYS.put(GLFW_KEY_KP_ENTER, "confirm");
        KEYS.put(GLFW_KEY_MINUS, "slower");
        KEYS.put(GLFW_KEY_KP_SUBTRACT, "slower");
        KEYS.put(GLFW_KEY_EQUAL, "faster");
        KEYS.put(GLFW_KEY_KP_ADD, "faster");
        // 1..6 select a weapon, 7..9 the red, green and blue cards, 0 goes back to the bare
        // hand, as F1..F0 do in the original
        for (int i = 0; i <= 9; i++) {
            KEYS.put(GLFW_KEY_0 + i, "weapon" + i);
        }
    }

    public static void main(String[] args) {
        // exit explicitly: once a Swing dialog has been shown, the AWT thread keeps the JVM alive
        GameDisks disks = null;
        try {
            disks = Disks.launch();
        } catch (Exception e) {
            e.printStackTrace();
            System.exit(1);
        }
        if (disks == null) {
            System.exit(0);
        }
        String want = args.length > 0 ? args[0] : null;

        KitWindow window = KitWindow.open("Citadel", "citadel",
                new Geometry(CitadelGame.WIDTH, CitadelGame.HEIGHT, 1));
        // the keyboard goes to the game as named actions; the pad is for gamepads
        window.unbind(GLFW_KEY_LEFT).unbind(GLFW_KEY_RIGHT).unbind(GLFW_KEY_UP).unbind(GLFW_KEY_DOWN)
                .unbind(GLFW_KEY_LEFT_CONTROL).unbind(GLFW_KEY_RIGHT_CONTROL);
        window.settings().threeD(true);
        // the kit's output: OpenAL, or Java Sound when OpenAL does not open (-Dkit.audio=...)
        GameSound sound = new GameSound(DesktopAudio.open());
        CitadelGame game = new CitadelGame(disks, want, sound, Disks.saves(), window::close);
        game.settings(window.settings());
        game.mouse(window.mouse(), window::grabMouse);
        window.onKey((key, scancode, pressed, mods) -> {
            char letter = KitWindow.letter(key, scancode);
            String action = letter == 'M' ? "map" : KEYS.get(key);
            if (action != null) {
                game.action(action, pressed);
            }
            if (key == GLFW_KEY_Z) {
                game.action("szum", pressed);
            }
            game.typed(letter, pressed);
        });
        window.run(game);
        sound.close();
        System.exit(0);
    }
}
