package fr.eloane.citadel.game;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import fr.eloane.citadel.core.GameState;
import fr.eloane.citadel.core.KaneFont;
import fr.eloane.citadel.core.Level;
import fr.eloane.citadel.core.SaveGame;
import fr.eloane.citadel.core.Structure;
import fr.eloane.citadel.core.disk.GameDisks;

import fr.eloane.kit.data.Saves;
import fr.eloane.kit.display.Button;
import fr.eloane.kit.display.DisplaySettings;
import fr.eloane.kit.display.Frame;
import fr.eloane.kit.display.Gl;
import fr.eloane.kit.display.GlGame;
import fr.eloane.kit.display.Mouse;
import fr.eloane.kit.display.Pad;

/**
 * The game: the server's front end, and play, on the studio's kit.
 *
 * The original is three programs chained by a loader — an intro player, SERVER with the menus,
 * and the engine. Here {@link Server} runs SERVER's flow as a script of its own, and hands a
 * level over to this class to play; the engine's answer (finished, killed, or ESC) goes back to
 * it, as {@code do_JakiKoniec} does.
 *
 * The kit steps the game fifty times a second and draws it as often as the screen refreshes: the
 * server's screens as a 320 by 200 picture ({@link #frame}), a level in OpenGL ({@link #render})
 * at the resolution chosen in the Options, with the camera carried smoothly between two steps.
 *
 * Input arrives as the named actions the jMonkeyEngine version had — from the keyboard through
 * {@link #action} and {@link #typed}, from the mouse, and from a gamepad or the touch pad through
 * {@link Pad}. Controls: the mouse turns, W/S walk, A/D strafe, left mouse or Ctrl fires, E or
 * right mouse uses the wall you are facing, 1..6 pick a weapon, 0 the bare hand, M toggles the
 * automap, P pauses, ESC leaves the level for the hangar, F5 and F9 save and load. In the menus
 * the arrows (or W/S/A/D) move and ENTER, SPACE or a mouse button picks.
 */
public final class CitadelGame implements GlGame, Server.Host {

    /** The original's screen, which the server's pictures and the HUD are laid out in. */
    public static final int WIDTH = Display.W;
    public static final int HEIGHT = Display.H;

    private static final float EYE_HEIGHT = LevelGeometry.WALL_H * 0.55f;
    /** jME handed the mouse over as pixels / 1024, then multiplied: 30 to turn, 2 to pitch. */
    private static final float MOUSE_TURN = 30f / 1024f;
    private static final float MOUSE_PITCH = 2f / 1024f;
    private static final float MAX_PITCH = (float) (Math.PI / 4);

    /** A map to go straight into, or null for the front end. */
    private final String requested;
    private final Runnable onQuit;
    /** The chip and its output, which the music and the effects play on. */
    private final GameSound audio;
    private final Saves saves;

    private final Assets assets;
    private Level level;
    private GameState game;
    private LevelGeometry geometry;
    private final LevelView view = new LevelView();
    private final SoundSystem sound;
    private final Automap automap = new Automap();
    private final Compass compass = new Compass();
    private final HeartMonitor heartMonitor = new HeartMonitor();
    private final BombGauge bombGauge;
    /** The original status panel, drawn over the bottom of the view. */
    private HudPanel hudPanelView;
    /** sv_Death, the blood that runs down the view before the death sequence. */
    private final BloodWipe bloodWipe = new BloodWipe();
    /** p_FadeColors, which takes the screen to black after it, or after leaving a level. */
    private final Fade fade = new Fade();
    /** sv_MAKE_SZUM, the static burst when a shot lands or the player walks into a wall. */
    private final Interference interference = new Interference();
    /** TELEPORT, the chaos-table dissolve from the view being left to the one arrived in. */
    private Dissolve dissolve;
    /** The weapon in hand, and ci_DrawWeapon's reveal when it changes. */
    private WeaponDisplay weaponDisplay;
    /**
     * The port's readout, the things the original never showed, on a dark band at the top: for
     * development only, with {@code -Dcitadel.readout}.
     */
    private static final boolean READOUT = Boolean.getBoolean("citadel.readout");
    private final Layer band = new Layer(1, 1).place(0, 0, Layer.SCREEN_W, 8);
    private final Layer readout = new Layer(Layer.SCREEN_W, KaneFont.GLYPH_H)
            .place(2, 0.75f, Layer.SCREEN_W / 2f, KaneFont.GLYPH_H / 2f);
    private final KaneFont font;
    private String readoutText = "";

    private boolean forward, back, left, right, turnLeft, turnRight;
    private float mouseTurn;
    private float pitch;

    private final Display display;
    private final Music music;
    private final Server server;
    private final Screens screens;

    private DisplaySettings settings;
    private Mouse mouse;
    private Consumer<Boolean> grab = on -> { };
    private boolean grabbed;
    private int heldButtons;
    private boolean mouseLeft;
    private boolean mouseRight;

    private double stepsPerSecond = GameState.FRAMES_PER_SECOND;
    private long lastStep = System.nanoTime();
    /** The camera at the last two steps, x, y, z then the look vector, for smooth drawing. */
    private final float[] cameraBefore = new float[6];
    private final float[] cameraNow = new float[6];
    private boolean cameraSet;

    /** The verification path (-Dkit.screenshot): no input but what the properties script. */
    private final boolean verifying = System.getProperty("kit.screenshot") != null;
    private int frame;

    /**
     * @param requested a map to go straight into, or null for the front end
     * @param audio     the sound chip and its output; {@link GameSound#silent} for none
     * @param saves     the kit's saves folder, which holds the save file
     * @param onQuit    closes the window, once the player has left from the title
     */
    public CitadelGame(GameDisks disks, String requested, GameSound audio, Saves saves,
                       Runnable onQuit) {
        this.requested = requested;
        this.onQuit = onQuit;
        this.audio = audio;
        this.saves = saves;
        assets = new Assets(disks);
        String paceProperty = System.getProperty("citadel.pace");
        if (paceProperty != null) {
            loopPace = Float.parseFloat(paceProperty);
        }
        try {
            texts = fr.eloane.citadel.core.TextTable.loadFrom(assets.data());
        } catch (Exception e) {
            System.out.println("no TEXT file found, using plain wording");
        }
        try {
            // sv_sinus, which every step and every shot is turned with, lies in ST.DAT
            fr.eloane.citadel.core.GameState.useSineTable(fr.eloane.citadel.core.SoundTable.samples(
                    assets.data().read("GAME/Store/ST.DAT")));
        } catch (Exception e) {
            System.out.println("no ST.DAT, turning with an approximate sine table");
        }
        sound = new SoundSystem(audio, assets);
        try {
            dissolve = new Dissolve(fr.eloane.citadel.core.ChaosTable.loadFrom(assets.data()));
        } catch (Exception e) {
            System.out.println("no CHAOSTAC.DAT, teleports will cut straight over");
        }
        try {
            weaponDisplay = new WeaponDisplay(assets, fr.eloane.citadel.core.WeaponChange.loadFrom(assets.data()));
        } catch (Exception e) {
            System.out.println("no CHAOSTAB.DAT, weapons will appear at once");
        }
        bombGauge = new BombGauge(assets);
        try {
            hudPanelView = new HudPanel(assets, 1);
            HudPanel.place(compass.layer(), HudPanel.COMPASS_X, HudPanel.COMPASS_ROW, 32, 27);
            HudPanel.place(heartMonitor.layer(), HudPanel.HEART_X, HudPanel.HEART_ROW,
                    fr.eloane.citadel.core.Heart.WIDTH, fr.eloane.citadel.core.Heart.HEIGHT);
            HudPanel.place(bombGauge.layer(), HudPanel.BOMB_X, HudPanel.BOMB_ROW,
                    fr.eloane.citadel.core.BombGfx.WIDTH, fr.eloane.citadel.core.BombGfx.HEIGHT);
        } catch (Exception e) {
            System.out.println("no status panel artwork, keeping the plain readout: " + e);
        }
        band.argb()[0] = 0xb0000000;
        band.changed();

        try {
            font = KaneFont.loadFrom(assets.data());
        } catch (Exception e) {
            throw new IllegalStateException("cannot read the server's font", e);
        }
        screens = new Screens(assets, font);
        display = new Display();
        music = new Music(audio, assets.data());

        String screen = System.getProperty("citadel.screen");
        String start = screen;
        if (screen == null && requested != null) {
            String map = assets.findMap(requested);
            if (map == null) {
                throw new IllegalStateException("no map matching '" + requested + "' on "
                        + assets.data());
            }
            start = "play:" + map;
        }
        try {
            server = new Server(this, assets.data(), display, font,
                    hangarView(), mapView(), assets.cover().argb, start);
        } catch (Exception e) {
            throw new IllegalStateException("cannot read the server's screens", e);
        }
        mode = Mode.FRONT;
        setHudVisible(false);
        display.attach();
        server.start();
    }

    /** The display settings the window shows the game with: the shape of the picture. */
    public void settings(DisplaySettings s) {
        settings = s;
    }

    /** The mouse, and the way to capture it while a level is played. */
    public void mouse(Mouse m, Consumer<Boolean> grabber) {
        mouse = m;
        grab = grabber;
        grabbed = false;
        updateGrab();
    }

    private HangarView hangarView() throws Exception {
        fr.eloane.citadel.core.RawScreen h = assets.raw("INTRO/GFX/Hangar_ENG.rawb", 320, 6, 128);
        return new HangarView(display, fr.eloane.citadel.core.KaneFont.loadFrom(assets.data()),
                h.indices(), palette12(h.palette, 32), assets.data().read("GAME/Store/HangarTab.dat"));
    }

    private MapView mapView() throws Exception {
        fr.eloane.citadel.core.RawScreen m = assets.raw("INTRO/GFX/MAPKA.rawb", 320, 6, 128);
        return new MapView(display, fr.eloane.citadel.core.HudGfx.loadFrom(assets.data()),
                m.indices(), palette12(m.palette, 32), assets.arrowIndices(), 11);
    }

    private static int[] palette12(int[] argb, int count) {
        int[] out = new int[count];
        for (int i = 0; i < count; i++) {
            out[i] = Display.rgb12(argb[i]);
        }
        return out;
    }

    // --------------------------------------------------------------- the host

    @Override
    public void playMusic(String path) {
        music.play(path);
    }

    @Override
    public void stopMusic() {
        music.stop();
    }

    @Override
    public Saves saves() {
        return saves;
    }

    @Override
    public void quit() {
        onQuit.run();
    }

    /**
     * The engine's start: STRUCTURE into the level's state (energy, Glowica, the guns, the
     * difficulty), then what the engine does with them.
     */
    @Override
    public void startLevel(String mapName, Structure structure, boolean training) {
        try {
            level = assets.level(mapName);
        } catch (Exception e) {
            System.out.println("cannot load " + mapName + ": " + e);
            server.levelEnded(Server.Result.ESCAPE, 0);
            return;
        }
        currentMap = mapName;
        levelStructure = structure;
        levelStart = structure.copy();
        this.training = training;
        game = new GameState(level);
        game.setTexts(texts);
        game.setLoopHz(loopPace);
        structure.toGame(game);
        game.beginLevel();
        String at = System.getProperty("citadel.at");
        if (at != null) {
            String[] parts = at.split(",");
            game.posX = Integer.parseInt(parts[0].trim()) * Level.CELL_UNITS + Level.CELL_UNITS / 2;
            game.posY = Integer.parseInt(parts[1].trim()) * Level.CELL_UNITS + Level.CELL_UNITS / 2;
            if (parts.length > 2) {
                game.angle = Integer.parseInt(parts[2].trim()) & 511;
            }
        }
        int complex = Assets.complexOf(mapName);
        geometry = new LevelGeometry(level, assets, complex);
        geometry.build();
        try {
            if (hudPanelView != null) {
                hudPanelView.setComplex(complex);
            }
            compass.setColour(assets.panelColour(complex, 1));
        } catch (Exception e) {
            System.out.println("no palette for complex " + complex + ": " + e);
        }
        if (dissolve != null) {
            dissolve.clearBackdrop();
        }
        fade.clear();
        bloodWipe.clear();
        exit = Exit.NONE;
        paused = false;
        pitch = 0f;
        forward = back = left = right = turnLeft = turnRight = false;
        firing = false;
        mouseTurn = 0f;
        display.detach();
        mode = Mode.PLAYING;
        setHudVisible(true);
        cameraSet = false;
        syncCamera();
        System.out.println("loaded " + level + "  (complex " + complex + ")");
    }

    /**
     * The engine's way out: STRUCTURE gets energy, Glowica, the kills, the time and the guns
     * back, and the server carries on with what the engine returned.
     */
    private void finishLevel(Server.Result r, int slot) {
        levelStructure.fromGame(game);
        if (dissolve != null) {
            dissolve.clearBackdrop();
        }
        fade.clear();
        bloodWipe.clear();
        interference.update(false, 0);
        sound.stop();
        mode = Mode.FRONT;
        setHudVisible(false);
        screens.hide();
        display.black();
        display.attach();
        server.levelEnded(r, slot);
    }

    // --------------------------------------------------------------- input

    /**
     * A key as the jME version named them: fwd, back, left, right, turnL, turnR, use, space,
     * fire, map, pause, escape, save, load, confirm, slower, faster, weapon0 to weapon9.
     */
    public void action(String name, boolean pressed) {
        if (mode == Mode.FRONT) {
            serveFrontKey(name, pressed);
            return;
        }
        if (mode == Mode.SLOTS) {
            if (pressed) {
                serveSlotKey(name);
            }
            return;
        }
        if (game == null || exit != Exit.NONE || game.isPlayerDead()) {
            return;                                 // tst sv_EndLevel / bmi cc_NoKey
        }
        if ("pause".equals(name) && pressed) {
            togglePause();
            return;
        }
        if ("map".equals(name) && pressed) {
            toggleMap();
            return;
        }
        if ("escape".equals(name) && pressed) {
            finishLevel(Server.Result.ESCAPE, 0);   // cc_esc: back to s
            return;
        }
        if (paused) {
            return;
        }
        if ("fwd".equals(name)) {
            forward = pressed;
        } else if ("back".equals(name)) {
            back = pressed;
        } else if ("left".equals(name)) {
            left = pressed;
        } else if ("right".equals(name)) {
            right = pressed;
        } else if ("turnL".equals(name)) {
            turnLeft = pressed;
        } else if ("turnR".equals(name)) {
            turnRight = pressed;
        } else if (("use".equals(name) || "space".equals(name)) && pressed) {
            game.use();
        } else if ("slower".equals(name) && pressed) {
            setPace(game.loopHz() - 2f);
        } else if ("faster".equals(name) && pressed) {
            setPace(game.loopHz() + 2f);
        } else if ("save".equals(name) && pressed && !training) {
            openSlots(true);
        } else if ("load".equals(name) && pressed) {
            openSlots(false);
        } else if ("fire".equals(name)) {
            firing = pressed;
            game.holdTrigger(pressed);
            // the machinegun fires from the loop, once a pass, while the button is held
            if (pressed && game.inventory.current != MACHINEGUN) {
                game.fire();
            }
        } else if ("szum".equals(name) && pressed) {
            // cc_z: the key at Z's place turns the interference burst on and off, as in the
            // original, whose raw key codes are places on the keyboard rather than letters
            game.toggleSzum();
        } else if ("nextWeapon".equals(name) && pressed) {
            nextWeapon();
        } else if (name.startsWith("weapon") && pressed) {
            int slot = name.charAt(name.length() - 1) - '0';
            // ci_NewWeapon refuses silently
            game.inventory.select(slot);
        }
    }

    /** A gamepad's or the touch pad's way through the guns: the next one held, round to the hand. */
    private void nextWeapon() {
        int from = game.inventory.current;
        for (int i = 1; i <= 6; i++) {
            int slot = (from + i) % 7;
            game.inventory.select(slot);
            if (game.inventory.current != from) {
                return;
            }
        }
    }

    /**
     * CheckCodes watches every key the player presses, so the cheats need the raw stream rather
     * than the named actions. The engine stores movement keys in the same ring, which is why the
     * overlap with W, A, S, D and E does not matter. The front end counts keys held for the
     * scrollers, which stop while one is down.
     *
     * @param letter the key's letter, or 0 for a key that has none
     */
    public void typed(char letter, boolean pressed) {
        if (mode == Mode.FRONT) {
            FrontScript.Input in = server.input;
            if (pressed) {
                in.keysHeld++;
                in.key = true;
            } else {
                in.keysHeld = Math.max(0, in.keysHeld - 1);
            }
            return;
        }
        if (mode != Mode.PLAYING || !pressed || paused || letter == 0 || game == null) {
            return;
        }
        game.typeLetter(letter);
    }

    /**
     * The server's keys (NewLev2) and GetDirs: the cursor keys latch el_DIR, RETURN, ENTER,
     * SPACE and ESC are el_DIR+8 in KeyMode 0 and 3, and so is a button.
     */
    private void serveFrontKey(String name, boolean pressed) {
        FrontScript.Input in = server.input;
        boolean mouseLike = "fire".equals(name) || "use".equals(name);
        if (mouseLike) {
            in.buttonHeld = pressed;
        }
        if ("space".equals(name)) {
            in.spaceHeld = pressed;
        }
        if (!pressed) {
            return;
        }
        if ("escape".equals(name) && server.onTitle) {
            quit();                                 // the port's way out of the game
            return;
        }
        switch (name) {
            case "fwd" -> in.up = true;
            case "back" -> in.down = true;
            case "left", "turnL" -> in.left = true;
            case "right", "turnR" -> in.right = true;
            case "confirm", "escape" -> {
                in.fire = true;
                in.quitKey = true;
            }
            case "space" -> in.fire = true;
            case "fire", "use" -> {
                in.fire = true;
                in.button = true;
            }
            default -> {
                // nothing the server reads
            }
        }
    }

    /** What each button of a gamepad or of the touch pad does. */
    private static final Object[][] PAD = {
            {Button.UP, "fwd"}, {Button.DOWN, "back"}, {Button.LEFT, "turnL"}, {Button.RIGHT, "turnR"},
            {Button.L, "left"}, {Button.R, "right"}, {Button.FIRE, "fire"}, {Button.FIRE2, "use"},
            {Button.X, "nextWeapon"}, {Button.Y, "map"}, {Button.START, "escape"}, {Button.SELECT, "pause"},
    };

    private void padActions(Pad pad) {
        for (Object[] p : PAD) {
            Button b = (Button) p[0];
            boolean now = pad.held(b);
            boolean was = (heldButtons & b.bit()) != 0;
            if (now != was) {
                heldButtons ^= b.bit();
                action((String) p[1], now);
            }
        }
    }

    /** The mouse's buttons are fire and use, as jME mapped them; its motion turns and pitches. */
    private void mouseActions() {
        if (mouse == null) {
            return;
        }
        boolean l = mouse.held(Mouse.LEFT);
        boolean r = mouse.held(Mouse.RIGHT);
        if (l != mouseLeft) {
            mouseLeft = l;
            action("fire", l);
        }
        if (r != mouseRight) {
            mouseRight = r;
            action("use", r);
        }
        double[] d = mouse.takeMotion();
        if (mode != Mode.PLAYING || paused || !mouse.captured()) {
            return;
        }
        mouseTurn += (float) d[0] * MOUSE_TURN;
        // the window's y grows downwards: moving the mouse up looks up
        pitch = Math.max(-MAX_PITCH, Math.min(MAX_PITCH, pitch - (float) d[1] * MOUSE_PITCH));
    }

    private void updateGrab() {
        boolean want = mode == Mode.PLAYING && !verifying;
        if (want != grabbed) {
            grabbed = want;
            grab.accept(want);
        }
    }

    /**
     * The machinegun keeps firing while the button is held; every other weapon needs the trigger
     * released, which is what the cc_RequestTab dance in Check_RMB amounts to.
     */
    private boolean firing;
    private static final int MACHINEGUN = 3;

    private String currentMap;
    /** STRUCTURE, which the level writes back into when it is over. */
    private Structure levelStructure;
    /** STRUCTURE as the level began, which the port's quick save keeps. */
    private Structure levelStart;
    private boolean training;

    private fr.eloane.citadel.core.TextTable texts;

    /** What the game is doing: the server's screens, play, or the quick save picker. */
    private enum Mode { FRONT, PLAYING, SLOTS }

    private Mode mode = Mode.FRONT;

    // ------------------------------------------------- the port's quick save and load

    private boolean slotSave;
    private int slotIndex;

    /**
     * F5 and F9, which the original does not have: it saves only in ENDLEVEL_PART and loads only
     * from the hangar. F5 writes the slot that ENDLEVEL_PART would have written after the level
     * before this one, so loading it starts this level over as it began; F9 loads a slot the way
     * LOAD GAME does.
     */
    private void openSlots(boolean save) {
        slotSave = save;
        slotIndex = 0;
        mode = Mode.SLOTS;
        setHudVisible(false);
        paintSlots();
    }

    private SaveGame slots() {
        try {
            java.util.Optional<byte[]> saved = saves.readBytes(Server.SAVE_FILE);
            if (saved.isPresent()) {
                return SaveGame.of(saved.get());
            }
            return SaveGame.of(assets.data().read("GAME/Store/Savegame.DAT"));
        } catch (Exception e) {
            return SaveGame.empty();
        }
    }

    private void paintSlots() {
        SaveGame save = slots();
        List<String> lines = new ArrayList<String>();
        for (int i = 0; i < SaveGame.SLOT_COUNT; i++) {
            lines.add(String.format("%d %s", i + 1, save.isEmpty(i) ? "- free -" : save.name(i).trim()));
        }
        screens.showList(slotSave ? "SAVE GAME" : "LOAD GAME", lines, slotIndex,
                "W/S or arrows to choose    ENTER to confirm    ESC to go back");
    }

    private void serveSlotKey(String name) {
        if ("fwd".equals(name)) {
            slotIndex = (slotIndex + SaveGame.SLOT_COUNT - 1) % SaveGame.SLOT_COUNT;
            paintSlots();
        } else if ("back".equals(name)) {
            slotIndex = (slotIndex + 1) % SaveGame.SLOT_COUNT;
            paintSlots();
        } else if ("escape".equals(name) || "use".equals(name)) {
            backToPlay();
        } else if ("confirm".equals(name) || "fire".equals(name)) {
            SaveGame save = slots();
            if (slotSave) {
                Structure s = levelStart.copy();
                s.setLevel(s.level() - 1);
                save.store(slotIndex, s, SaveGame.slotName(s.complex(), s.level()), null);
                try {
                    saves.writeBytes(Server.SAVE_FILE, save.bytes());
                } catch (Exception e) {
                    System.out.println("cannot save: " + e.getMessage());
                }
                backToPlay();
            } else if (save.isOccupied(slotIndex)) {
                screens.hide();
                mode = Mode.PLAYING;
                finishLevel(Server.Result.LOAD, slotIndex);
            }
        }
    }

    private void backToPlay() {
        screens.hide();
        mode = Mode.PLAYING;
        setHudVisible(true);
    }

    /** The in-game overlays only belong on screen while the world is up. */
    private void setHudVisible(boolean visible) {
        hudVisible = visible;
        if (hudPanelView != null) {
            hudPanelView.strip().visible = visible;
            hudPanelView.overlay().visible = visible;
        }
        band.visible = visible && READOUT;
        readout.visible = visible && READOUT;
        heartMonitor.layer().visible = visible;
        compass.layer().visible = visible;
        refreshHudPictures();
    }

    private boolean hudVisible;

    /** The layers whose showing depends on more than the HUD being up. */
    private void refreshHudPictures() {
        automap.layer().visible = hudVisible && automap.isVisible();
        bombGauge.layer().visible = hudVisible && bombGauge.hasPicture();
        if (weaponDisplay != null && weaponDisplay.layer() != null) {
            weaponDisplay.layer().visible = hudVisible && weaponDisplay.hasPicture();
        }
    }

    /** Bottom to top, as the engine draws them: the view's effects, the panel, its furniture, text. */
    private List<Layer> layers() {
        List<Layer> out = new ArrayList<>();
        out.add(interference.layer());
        if (hudPanelView != null) {
            out.add(hudPanelView.strip());
        }
        out.add(automap.layer());
        out.add(compass.layer());
        out.add(heartMonitor.layer());
        out.add(bombGauge.layer());
        if (weaponDisplay != null) {
            out.add(weaponDisplay.layer());
        }
        out.add(band);
        if (hudPanelView != null) {
            out.add(hudPanelView.overlay());
        }
        out.add(readout);
        out.add(bloodWipe.layer());
        out.add(fade.layer());
        return out;
    }

    // ---------------------------------------------------------------- pause

    /**
     * True while GameState holds MAIN_LOOP ({@link GameState#isHalted}): sv_Pause from P, or the
     * map. The rules keep the pause, its SCROLL 37, 38 and 41 and the level clock; this only
     * mirrors it so input is ignored meanwhile.
     */
    private boolean paused;

    private void togglePause() {
        game.togglePause();
        releaseControls();
    }

    /** cc_m: M or TAB, paused or not. The map holds the game for as long as it is up (ServeMap). */
    private void toggleMap() {
        game.toggleMap();
        if (automap.isVisible() != game.isMapOn()) {
            automap.toggle();
        }
        refreshHudPictures();
        releaseControls();
    }

    private void releaseControls() {
        paused = game.isHalted();
        forward = back = left = right = turnLeft = turnRight = false;
        firing = false;
        game.holdTrigger(false);
    }

    /**
     * Game pace, in passes of MAIN_LOOP per second. The original is bounded by how fast the
     * software renderer could go, which is not recorded anywhere, so this is exposed as a setting:
     * it governs walking, turning, doors and how quickly enemies notice you, all at once.
     */
    private void setPace(float hz) {
        game.setLoopHz(hz);
        loopPace = game.loopHz();
        game.note(String.format("pace %.0f loops/s", loopPace));
    }

    private float loopPace = GameState.DEFAULT_LOOP_HZ;

    // -------------------------------------------------------------- the kit

    @Override
    public void pace(double steps) {
        stepsPerSecond = steps;
        audio.pace(steps);
    }

    @Override
    public void paused(boolean on) {
        audio.pause(on);
    }

    @Override
    public void glInit(Gl gl) {
        view.glInit(gl);
    }

    @Override
    public boolean scene() {
        return mode == Mode.PLAYING && geometry != null;
    }

    @Override
    public Frame frame() {
        if (mode == Mode.SLOTS && screens.isShowing()) {
            return screens.frame();
        }
        display.upload();
        return display.frame();
    }

    @Override
    public void render(Gl gl, int width, int height, DisplaySettings.Render3D resolution) {
        double t = Math.min(1, Math.max(0, (System.nanoTime() - lastStep) / 1e9 * stepsPerSecond));
        float[] eye = new float[3];
        float[] look = new float[3];
        for (int i = 0; i < 3; i++) {
            eye[i] = (float) (cameraBefore[i] + (cameraNow[i] - cameraBefore[i]) * t);
            look[i] = (float) (cameraBefore[3 + i] + (cameraNow[3 + i] - cameraBefore[3 + i]) * t);
        }
        float aspect = settings != null && settings.aspect() == DisplaySettings.Aspect.TV
                ? 4f / 3f : WIDTH / (float) HEIGHT;
        view.render(gl, width, height, geometry, eye, look, aspect, dissolve, layers());
    }

    @Override
    public void close() {
        music.stop();
        sound.stop();
    }

    // -------------------------------------------------------------- update

    /** VBLANKs owed to the server's script. */
    private float vblanks;

    @Override
    public void step(Pad pad) {
        lastStep = System.nanoTime();
        float tpf = (float) (1 / stepsPerSecond);
        if (!verifying) {
            padActions(pad);
            mouseActions();
        }
        if (verifying) {
            serveVerification();
        }
        update(tpf);
        updateGrab();
        // the sound of this step, music and effects, goes to the output
        audio.step();
    }

    private void update(float tpf) {
        if (mode == Mode.FRONT) {
            serveFront(tpf);
            return;
        }
        if (mode != Mode.PLAYING) {
            return;
        }
        if (paused) {
            game.update(0f, 0f, 0f, Math.min(tpf, 0.1f));   // only the level clock runs
            updateHud(tpf);
            return;
        }

        float fwd = (forward ? 1f : 0f) - (back ? 1f : 0f);
        float strafe = (right ? 1f : 0f) - (left ? 1f : 0f);
        // The engine's plane is (X, Y) with Y north; OpenGL's is (X, Z) with Z coming towards the
        // viewer, which is its mirror image. So an angle that sweeps clockwise in the engine
        // sweeps anticlockwise on screen, and the turn input is negated here — at the boundary,
        // where the handedness actually changes — rather than in the rules, which are tested
        // against the engine's own compass.
        float turn = -((turnRight ? 1f : 0f) - (turnLeft ? 1f : 0f) + mouseTurn);
        mouseTurn = 0f;

        if (verifying && System.getProperty("citadel.walk") == null) {
            fwd = strafe = turn = 0f;   // no input on the verification path
        }

        if (exit == Exit.NONE) {
            game.holdTrigger(firing);
            game.update(fwd, strafe, turn, Math.min(tpf, 0.1f));
        }

        if (game.isPlayerDead()) {
            serveDying(tpf);
            if (mode != Mode.PLAYING) {
                return;
            }
        } else if (game.isLevelComplete() || exit != Exit.NONE) {
            serveExit(tpf);
            if (mode != Mode.PLAYING) {
                return;
            }
        }

        if (game.consumeGeometryDirty()) {
            geometry.rebuild();
        }
        geometry.syncAnimations(game);
        geometry.syncDoors(game);
        geometry.syncMoving(game);
        automap.update(game);
        compass.update(game);
        heartMonitor.update(game);
        bombGauge.update(game, Assets.complexOf(currentMap));
        interference.update(game.szumActive(), game.szumFrame());
        if (weaponDisplay != null) {
            weaponDisplay.sync(game, Assets.complexOf(currentMap));
            weaponDisplay.update(tpf);
            if (hudPanelView != null && weaponDisplay.layer() != null) {
                HudPanel.place(weaponDisplay.layer(), HudPanel.WEAPON_X, HudPanel.WEAPON_ROW, 32, 27);
            }
        }
        refreshHudPictures();
        sound.serve(game);
        if (exit == Exit.NONE) {
            serveTeleport(tpf);
        }
        if (!holdingCamera) {
            syncCamera();
        }
        updateHud(tpf);
    }

    /** The server's script, one VBLANK at a time, and whatever it asked of this thread. */
    private void serveFront(float tpf) {
        int owed;
        if (verifying) {
            owed = Integer.getInteger("citadel.vblanks", 1);
        } else {
            vblanks += tpf * GameState.FRAMES_PER_SECOND;
            owed = (int) Math.min(vblanks, 6f);
            vblanks -= (int) vblanks;
        }
        for (int i = 0; i < owed && mode == Mode.FRONT; i++) {
            server.tick();
            for (Runnable r : server.drain()) {
                r.run();
            }
        }
        if (server.isFinished()) {
            quit();
        }
    }

    /**
     * The verification path, driven by properties since it has no player: -Dcitadel.cheat types a
     * code, -Dcitadel.hurt=999 kills the player so the death can be looked at, -Dcitadel.walk=N
     * walks forward for N steps, -Dcitadel.screen=gameover presses fire once zabity is up. The
     * kit takes the picture (-Dkit.screenshot, -Dkit.screenshot.after).
     */
    private void serveVerification() {
        frame++;
        String cheat = System.getProperty("citadel.cheat");
        if (cheat != null && frame == 3 && mode == Mode.PLAYING) {
            for (char ch : cheat.toCharArray()) {
                game.typeLetter(ch);
            }
        }
        String hurt = System.getProperty("citadel.hurt");
        if (hurt != null && frame == 3 && mode == Mode.PLAYING) {
            game.inventory.hurt(Integer.parseInt(hurt));
        }
        String walk = System.getProperty("citadel.walk");
        forward = walk != null && frame < Integer.parseInt(walk);
        if ("gameover".equals(System.getProperty("citadel.screen")) && frame == 64) {
            server.input.fire = true;
        }
    }

    // ------------------------------------------------------- leaving a level

    /** Where the way out of a level has got to. */
    private enum Exit { NONE, CAPTURE, DISSOLVE, FADE }

    private Exit exit = Exit.NONE;

    /**
     * EndLevel on reaching the exit: the window cleared in the hidden screen, TELEPORT dissolving
     * the view into it, p_FadeColors, and back to the server with a good end.
     */
    private void serveExit(float tpf) {
        switch (exit) {
            case NONE -> {
                if (dissolve != null) {
                    dissolve.arm();
                    exit = Exit.CAPTURE;
                } else {
                    fade.start();
                    exit = Exit.FADE;
                }
            }
            case CAPTURE -> {
                if (dissolve.isCaptured()) {
                    dissolve.startIntoBlack();
                    exit = Exit.DISSOLVE;
                }
            }
            case DISSOLVE -> {
                dissolve.update(tpf);
                if (!dissolve.isRunning()) {
                    fade.start();
                    exit = Exit.FADE;
                }
            }
            case FADE -> {
                fade.update(tpf);
                if (fade.isDone()) {
                    finishLevel(training ? Server.Result.ESCAPE : Server.Result.GOOD, 0);
                }
            }
        }
    }

    /**
     * True from a teleport landing until the view has kept the frame it was showing: the camera
     * stays where it was meanwhile, so the frame held is the old view.
     */
    private boolean holdingCamera;
    private int holdSteps;

    /**
     * TELEPORT: keep the old view on screen until it has been drawn once more and kept, then
     * dissolve it away over the new one.
     */
    private void serveTeleport(float tpf) {
        if (dissolve == null) {
            return;
        }
        dissolve.update(tpf);
        if (holdingCamera) {
            if (dissolve.isCaptured() || ++holdSteps > 10) {
                holdingCamera = false;
                dissolve.start();
                cameraSet = false;          // the view jumps: no sliding across the level
            }
        } else if (game.consumeTeleported()) {
            holdingCamera = true;
            holdSteps = 0;
            dissolve.arm();
        }
    }

    /**
     * Points the camera along exactly the vector the player walks down.
     *
     * These must come from the same place. The camera used to build its own {@code (cos a, sin a)}
     * while movement used the engine's {@code (-cos a, sin a)}; they agree on Z and differ on X,
     * so facing north or south felt fine and facing east or west walked you backwards.
     */
    private void syncCamera() {
        System.arraycopy(cameraNow, 0, cameraBefore, 0, 6);
        if ("top".equals(System.getProperty("citadel.cam"))) {
            float mid = Level.GRID * LevelGeometry.CELL / 2f;
            set(cameraNow, mid, 70f, mid, 0f, -1f, 0.0001f);
        } else {
            float scale = LevelGeometry.CELL / Level.CELL_UNITS;
            float flat = (float) Math.cos(pitch);
            set(cameraNow, game.posX * scale, EYE_HEIGHT, game.posY * scale,
                    (float) GameState.forwardX(game.angle) * flat,
                    (float) Math.sin(pitch),
                    (float) GameState.forwardY(game.angle) * flat);
        }
        if (!cameraSet) {
            System.arraycopy(cameraNow, 0, cameraBefore, 0, 6);
            cameraSet = true;
        }
    }

    private static void set(float[] c, float x, float y, float z, float lx, float ly, float lz) {
        c[0] = x;
        c[1] = y;
        c[2] = z;
        c[3] = lx;
        c[4] = ly;
        c[5] = lz;
    }

    /**
     * sv_Death then p_FadeColors: blood runs down the view for about four and a half seconds,
     * then the screen goes to black, and only then does the server run the death sequence.
     *
     * EndLevel returns 0 while this is running, which is how the engine holds the game open; here
     * the same job is done by staying in PLAYING until both stages have finished.
     */
    private void serveDying(float tpf) {
        if (!bloodWipe.isRunning() && !bloodWipe.isDone()) {
            bloodWipe.start();
        }
        bloodWipe.update(tpf);
        if (!bloodWipe.isDone()) {
            return;
        }
        if (!fade.isRunning() && !fade.isDone()) {
            fade.start();
        }
        fade.update(tpf);
        if (fade.isDone()) {
            finishLevel(Server.Result.DEAD, 0);
        }
    }

    // ----------------------------------------------------------------- hud

    private String message = "";
    private float messageTimer;

    private void updateHud(float tpf) {
        List<String> events = game.drainLog();
        if (!events.isEmpty()) {
            message = events.get(events.size() - 1);
            messageTimer = 3f;
        } else if (messageTimer > 0f) {
            messageTimer -= tpf;
            if (messageTimer <= 0f) {
                message = "";
            }
        }
        fr.eloane.citadel.core.Inventory inv = game.inventory;
        if (hudPanelView != null) {
            hudPanelView.update(game, message.toUpperCase(), tpf);
        }
        // the panel carries energy, ammunition, the cards and the message, so this line is only
        // the things the original never showed: what is in hand, the clock, and where you are
        String text = String.format("%s%s  %d:%02d  (%d,%d) %s%s",
                fr.eloane.citadel.core.Inventory.WEAPON_NAMES[inv.current],
                inv.speedBoost > 0 ? " fast" : "",
                game.levelSeconds() / 60, game.levelSeconds() % 60,
                game.cellX(), game.cellY(),
                fr.eloane.citadel.core.MapFile.DIR_NAMES[game.facingDir()],
                paused ? "  paused"
                        : game.isPlayerDead() ? "  you are dead"
                        : game.isLevelComplete() ? "  exit reached" : "");
        if (!text.equals(readoutText)) {
            readoutText = text;
            paintReadout(text.toUpperCase(java.util.Locale.ROOT));
        }
    }

    /** One line of KANE.fnt, drawn at half size on the band. */
    private void paintReadout(String text) {
        int[] px = readout.argb();
        java.util.Arrays.fill(px, 0);
        int chars = Math.min(text.length(), Layer.SCREEN_W / KaneFont.GLYPH_W);
        for (int i = 0; i < chars; i++) {
            for (int r = 0; r < KaneFont.GLYPH_H; r++) {
                int bits = font.row(text.charAt(i), r);
                for (int x = 0; x < 8; x++) {
                    if (((bits >> (7 - x)) & 1) != 0) {
                        px[r * Layer.SCREEN_W + i * 8 + x] = 0xffffffff;
                    }
                }
            }
        }
        readout.changed();
    }
}
