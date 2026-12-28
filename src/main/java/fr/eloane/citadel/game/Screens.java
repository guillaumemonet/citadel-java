package fr.eloane.citadel.game;

import java.util.List;

import fr.eloane.citadel.core.KaneFont;

import fr.eloane.kit.display.Frame;

/**
 * The port's own quick save and load picker, F5 and F9 in play: a list over the hangar picture.
 *
 * The original only saves from ENDLEVEL_PART and only loads from the hangar's LOAD GAME, both of
 * which {@link Server} draws as SERVER does; this is an extra and looks like one, written with
 * the server's own font into the hangar's text panel.
 */
final class Screens {

    private static final int W = Display.W;
    private static final int H = Display.H;
    private static final int TEXT = 0xffeeeeee;
    private static final int MARKED = 0xffffcc33;

    private final Assets assets;
    private final KaneFont font;
    private final int[] picture = new int[W * H];
    private final Frame frame = new Frame(picture, W, H);
    private boolean showing;

    Screens(Assets assets, KaneFont font) {
        this.assets = assets;
        this.font = font;
    }

    boolean isShowing() {
        return showing;
    }

    Frame frame() {
        return frame;
    }

    /**
     * The hangar is where the server keeps its menus, and the picture has a text panel built into
     * it. MainServer copies from {@code SERoff}, which is {@code iff_screen+[53*40*6]+12}, and
     * walks 612 plane rows of 16 bytes; interleaved six planes deep that is x 96 to 223 and rows
     * 53 to 154: sixteen characters of KANE.fnt across, seven lines down.
     */
    private static final int PANEL_X = 96;
    private static final int PANEL_ROW = 53;
    private static final int PANEL_CHARS = 16;
    private static final int PANEL_H = 612 / 6;

    /**
     * A list with one entry marked, used for the five save slots. The prompt does not fit the
     * panel; ENTER, ESC and the arrows are in the README.
     */
    void showList(String heading, List<String> entries, int selected, String prompt) {
        showing = true;
        Assets.Sprite hangar = null;
        try {
            hangar = assets.hangar();
        } catch (Exception e) {
            System.out.println("cannot read the hangar: " + e.getMessage());
        }
        for (int i = 0; i < W * H; i++) {
            picture[i] = hangar != null ? 0xff000000 | hangar.argb[i] : 0xff000000;
        }
        int lines = entries.size() + 2;
        int top = PANEL_ROW + Math.max(0, (PANEL_H - lines * KaneFont.GLYPH_H) / 2);
        text(heading, top, TEXT);
        for (int i = 0; i < entries.size(); i++) {
            String line = (i == selected ? ">" : " ") + entries.get(i);
            text(line, top + (i + 2) * KaneFont.GLYPH_H, i == selected ? MARKED : TEXT);
        }
    }

    void hide() {
        showing = false;
    }

    /** One line of KANE.fnt, centred in the panel and cut to its width. */
    private void text(String s, int row, int colour) {
        String t = s.toUpperCase(java.util.Locale.ROOT);
        if (t.length() > PANEL_CHARS) {
            t = t.substring(0, PANEL_CHARS);
        }
        int x0 = PANEL_X + (PANEL_CHARS - t.length()) * KaneFont.GLYPH_W / 2;
        for (int i = 0; i < t.length(); i++) {
            for (int r = 0; r < KaneFont.GLYPH_H && row + r < H; r++) {
                int bits = font.row(t.charAt(i), r);
                for (int px = 0; px < 8; px++) {
                    if (((bits >> (7 - px)) & 1) != 0) {
                        picture[(row + r) * W + x0 + i * 8 + px] = colour;
                    }
                }
            }
        }
    }
}
