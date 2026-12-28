package fr.eloane.citadel.game;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import fr.eloane.citadel.core.BombGfx;
import fr.eloane.citadel.core.DataSource;
import fr.eloane.citadel.core.GfxLayout;
import fr.eloane.citadel.core.Level;
import fr.eloane.citadel.core.Palette;
import fr.eloane.citadel.core.RawScreen;
import fr.eloane.citadel.core.VirReader;
import fr.eloane.citadel.core.disk.GameDisks;

/**
 * The game's data, read from the original floppy images and decoded in memory.
 *
 * Nothing is converted ahead of time and nothing is written out: the graphics block of a complex
 * is rebuilt the way the engine builds it — {@code WALLSnA}, {@code WALLSnB}, {@code ENEMYnA},
 * {@code ENEMYnB} and {@code ITEMS01} back to back — sliced with the engine's own offset tables,
 * coloured with the complex's palette and handed to the view as pictures.
 */
public final class Assets {

    /** A decoded graphic, ARGB, row major from the top. */
    public static final class Sprite {
        public final int width;
        public final int height;
        public final int[] argb;

        Sprite(int width, int height, int[] argb) {
            this.width = width;
            this.height = height;
            this.argb = argb;
        }
    }

    private final GameDisks disks;
    private final Map<Integer, Map<String, Sprite>> complexes = new HashMap<Integer, Map<String, Sprite>>();

    public Assets(GameDisks disks) {
        this.disks = disks;
    }

    public DataSource data() {
        return disks;
    }

    // ------------------------------------------------------------ maps

    /** Every map on the disks, as file names such as LEVEL01A.MAP. */
    public List<String> mapNames() {
        List<String> out = new ArrayList<String>();
        for (String p : disks.paths()) {
            if (p.startsWith(Level.MAPS)) {
                out.add(p.substring(Level.MAPS.length()));
            }
        }
        return out;
    }

    /** The map named exactly, or the first whose name starts with {@code want}; null if none. */
    public String findMap(String want) {
        String needle = want.toUpperCase(Locale.ROOT);
        List<String> names = mapNames();
        for (String n : names) {
            if (n.equalsIgnoreCase(want)) {
                return n;
            }
        }
        for (String n : names) {
            if (n.toUpperCase(Locale.ROOT).startsWith(needle)) {
                return n;
            }
        }
        return null;
    }

    public boolean hasMap(String mapName) {
        return disks.has(Level.MAPS + mapName);
    }

    public Level level(String mapName) throws IOException {
        return Level.load(disks, mapName);
    }

    /** Complex number 1..8 for a map file name such as LEVEL03B.MAP. */
    public static int complexOf(String mapName) {
        for (int i = 0; i + 1 < mapName.length(); i++) {
            if (Character.isDigit(mapName.charAt(i)) && Character.isDigit(mapName.charAt(i + 1))) {
                int n = Integer.parseInt(mapName.substring(i, i + 2));
                return (n >= 1 && n <= 8) ? n : 1;
            }
        }
        return 1;
    }

    // ------------------------------------------------------------ graphics

    /** True when the complex has that graphic; unused sprite slots, all key colour, do not count. */
    public boolean exists(int complex, String group, int index) {
        return sprite(complex, group, index) != null;
    }

    /** A graphic of a complex, or null when the slot is unused. */
    public Sprite sprite(int complex, String group, int index) {
        return graphics(complex).get(group + "_" + index);
    }

    private Map<String, Sprite> graphics(int complex) {
        Map<String, Sprite> g = complexes.get(complex);
        if (g == null) {
            try {
                g = decode(complex);
            } catch (IOException e) {
                throw new IllegalStateException("cannot read the graphics of complex " + complex, e);
            }
            complexes.put(complex, g);
        }
        return g;
    }

    private Map<String, Sprite> decode(int complex) throws IOException {
        byte[] block = new byte[GfxLayout.BLOCK_SIZE];
        place(block, GfxLayout.WALLS_A, "GAME/Gfx_VIR/WALLS" + complex + "A.VIR");
        place(block, GfxLayout.WALLS_B, "GAME/Gfx_VIR/WALLS" + complex + "B.VIR");
        place(block, GfxLayout.ENEMY_A, "GAME/Gfx_VIR/ENEMY" + complex + "A.VIR");
        place(block, GfxLayout.ENEMY_B, "GAME/Gfx_VIR/ENEMY" + complex + "B.VIR");
        place(block, GfxLayout.ITEMS, "GAME/Gfx_VIR/ITEMS01.VIR");
        String cols = String.format("GAME/Gfx_VIR/COLS%02d.DAT", complex);
        Palette pal = Palette.load(cols, disks.read(disks.has(cols) ? cols : "GAME/Gfx_VIR/COLS01.DAT"));

        Map<String, Sprite> out = new HashMap<String, Sprite>();
        VirReader vir = new VirReader(block, true);
        for (GfxLayout.Entry e : GfxLayout.all()) {
            boolean sprite = !"wall".equals(e.group);
            if (sprite && vir.isBlank(e.offset, e.width, e.height)) {
                continue;
            }
            out.put(e.group + "_" + e.index, new Sprite(e.width, e.height,
                    vir.pixels(e.offset, e.width, e.height, pal.lut(sprite))));
        }

        // Store/Bomba.rawb, the six stages of the warhead gauge, in the complex's colours
        BombGfx bomb = BombGfx.loadFrom(disks);
        int[] lut = pal.lut(true);
        for (int stage = 0; stage < BombGfx.STAGES; stage++) {
            int[] px = bomb.pixels(stage);
            int[] argb = new int[px.length];
            for (int i = 0; i < px.length; i++) {
                argb[i] = lut[px[i] & 31];
            }
            out.put("bomb_" + stage, new Sprite(BombGfx.WIDTH, BombGfx.HEIGHT, argb));
        }
        return out;
    }

    /** One colour of a complex's panel palette, ARGB: COMPASS draws in 1, DrawBomb clears to 0. */
    public int panelColour(int complex, int index) throws IOException {
        String cols = String.format("GAME/Gfx_VIR/COLS%02d.DAT", complex);
        Palette pal = Palette.load(cols, disks.read(disks.has(cols) ? cols : "GAME/Gfx_VIR/COLS01.DAT"));
        return pal.lut(false)[index & 31];
    }

    /** The status panel, WINDOW1.RAW, in a complex's colours. */
    public Sprite panel(int complex, fr.eloane.citadel.core.HudGfx hud) throws IOException {
        String cols = String.format("GAME/Gfx_VIR/COLS%02d.DAT", complex);
        Palette pal = Palette.load(cols, disks.read(disks.has(cols) ? cols : "GAME/Gfx_VIR/COLS01.DAT"));
        int[] px = hud.panel();
        int[] lut = pal.lut(false);
        int[] argb = new int[px.length];
        for (int i = 0; i < px.length; i++) {
            argb[i] = lut[px[i] & 31];
        }
        return new Sprite(fr.eloane.citadel.core.HudGfx.SCREEN_W, fr.eloane.citadel.core.HudGfx.SCREEN_H, argb);
    }

    private void place(byte[] block, int at, String path) throws IOException {
        if (!disks.has(path)) {
            return;
        }
        byte[] d = disks.read(path);
        System.arraycopy(d, 0, block, at, Math.min(d.length, block.length - at));
    }

    // ------------------------------------------------------------ screens

    /** How the display shows a screen's six planes, if it has six. */
    private enum Mode { PLAIN, HAM, EHB }

    /** A headerless screen: interleaved bitplanes then the palette, as SERVER blits them. */
    private Sprite screen(String path, int width, int planes, int paletteBytes, Mode mode)
            throws IOException {
        Sprite cached = screens.get(path);
        if (cached == null) {
            RawScreen s = RawScreen.load(path, disks.read(path), width, planes, paletteBytes);
            int[] px = mode == Mode.HAM ? s.hamPixels() : mode == Mode.EHB ? s.ehbPixels() : s.pixels();
            cached = new Sprite(s.width, s.height, px);
            screens.put(path, cached);
        }
        return cached;
    }

    private final Map<String, Sprite> screens = new HashMap<String, Sprite>();

    /** A headerless screen as SERVER keeps it, indices and palette. */
    public RawScreen raw(String path, int width, int planes, int paletteBytes) throws IOException {
        return RawScreen.load(path, disks.read(path), width, planes, paletteBytes);
    }

    /** strzalka.rawb as palette indices, 16 by 11; 0 is where DrukArrow's mask lets the map through. */
    public int[] arrowIndices() throws IOException {
        return RawScreen.load("strzalka.rawb", disks.read("INTRO/GFX/strzalka.rawb"), 16, 6, 0)
                .indices();
    }

    /** The hangar, the server's menu backdrop. */
    public Sprite hangar() throws IOException {
        return screen("INTRO/GFX/Hangar_ENG.rawb", 320, 6, 128, Mode.EHB);
    }

    /** The complex map MAPA shows between levels. */
    public Sprite mapka() throws IOException {
        return screen("INTRO/GFX/MAPKA.rawb", 320, 6, 128, Mode.EHB);
    }

    /** The picture SERVER shows when the player is killed. */
    public Sprite zabity() throws IOException {
        return screen("INTRO/STORE/zabity.rawb", 320, 5, 64, Mode.PLAIN);
    }

    /** The cover picture, the title card. */
    public Sprite cover() throws IOException {
        return screen("INTRO/GFX/cytadela.rawb", 320, 6, 128, Mode.HAM);
    }

    /**
     * strzalka.rawb, the arrow MAPA bobs over the chosen target. 132 bytes is 2 by 11 in six
     * planes, and it is blitted straight into the map picture, so it borrows that palette, half
     * brite included.
     */
    public Sprite arrow() throws IOException {
        int[] palette = RawScreen.load("MAPKA.rawb", disks.read("INTRO/GFX/MAPKA.rawb"),
                320, 6, 128).ehbPalette();
        RawScreen a = RawScreen.load("strzalka.rawb", disks.read("INTRO/GFX/strzalka.rawb"),
                16, 6, 0);
        int[] idx = a.indices();
        int[] argb = new int[idx.length];
        for (int i = 0; i < idx.length; i++) {
            argb[i] = (idx[i] == 0) ? 0 : palette[idx[i] & 63];
        }
        return new Sprite(a.width, a.height, argb);
    }
}
