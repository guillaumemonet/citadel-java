package fr.eloane.citadel.game;

import fr.eloane.citadel.core.WeaponChange;

/**
 * The weapon in hand, and the way a new one arrives.
 *
 * The item sprites double as the held ones: an item worth n on the floor is sprite n-1, and
 * picking it up puts it in slot n-1, so the slot number indexes the sprite directly. Slot 0 is
 * the bare hand.
 *
 * ci_NewWeapon arms sv_ChaosAddr and ci_DrawWeapon then copies the new sprite in one pixel at a
 * time, 32 pixels every VBLANK in the order {@code Store/CHAOSTAB.DAT} gives, which is a
 * permutation of the 32 by 27 window. 27 frames, and the weapon has swapped. Nothing rearms it
 * when the trigger is pulled — the original has no recoil.
 *
 * The table addresses 27 rows and the converted sprites are square, so the rows are stretched to
 * fit, the same accommodation {@link Dissolve} makes for the window size.
 */
final class WeaponDisplay {

    private final Assets assets;
    private final WeaponChange order;

    /** Null until a weapon has been shown. */
    private Layer layer;
    /** The finished sprite, as ARGB; the layer starts empty and is filled from this. */
    private int[] sprite;
    private int width;
    private int height;

    private int shown = -1;
    private int frame;
    private float vblanks;
    private boolean revealing;
    private boolean hasPicture;

    WeaponDisplay(Assets assets, WeaponChange order) {
        this.assets = assets;
        this.order = order;
    }

    /**
     * Picks up a change of weapon and starts the reveal. Call every frame; it is a no-op while
     * the weapon in hand has not changed.
     */
    void sync(fr.eloane.citadel.core.GameState game, int complex) {
        int slot = game.inventory.current;
        if (slot == shown) {
            return;
        }
        shown = slot;
        // ci_NewWeapon: weapons show item sprite n, cards past them (cmpi #14,d1 / addi #12,d1)
        int icon = fr.eloane.citadel.core.Inventory.isCard(slot) ? slot + 6 : slot;
        if (!assets.exists(complex, "item", icon)) {
            hasPicture = false;
            revealing = false;
            return;
        }
        if (!load(assets.sprite(complex, "item", icon))) {
            return;
        }
        hasPicture = true;
        revealing = true;
        frame = 0;
        vblanks = 0f;
    }

    /** The layer, once a weapon has been shown; null before that. */
    Layer layer() {
        return layer;
    }

    /** False when the weapon in hand has no picture, so the HUD hides the layer. */
    boolean hasPicture() {
        return hasPicture;
    }

    /** ci_DrawWeapon is called from NewLev3, so the reveal runs on the VBLANK clock. */
    void update(float tpf) {
        if (!revealing) {
            return;
        }
        vblanks += tpf * fr.eloane.citadel.core.GameState.FRAMES_PER_SECOND;
        while (vblanks >= 1f && revealing) {
            vblanks -= 1f;
            reveal(frame++);
            if (frame >= WeaponChange.FRAMES) {
                revealing = false;
            }
        }
    }

    private void reveal(int f) {
        int[] px = layer.argb();
        for (int[] p : order.frame(f)) {
            int x0 = p[0] * width / WeaponChange.WIDTH;
            int x1 = (p[0] + 1) * width / WeaponChange.WIDTH;
            int y0 = p[1] * height / WeaponChange.HEIGHT;
            int y1 = (p[1] + 1) * height / WeaponChange.HEIGHT;
            for (int y = y0; y < y1 && y < height; y++) {
                for (int x = x0; x < x1 && x < width; x++) {
                    px[y * width + x] = sprite[y * width + x];
                }
            }
        }
        layer.changed();
    }

    /** Takes the decoded pixels, since the reveal works a pixel at a time. */
    private boolean load(Assets.Sprite img) {
        if (img == null) {
            return false;
        }
        width = img.width;
        height = img.height;
        sprite = img.argb;
        if (layer == null) {
            // a fresh picture is all clear, so the first weapon fades up out of nothing
            layer = new Layer(width, height);
        } else if (layer.width() != width || layer.height() != height) {
            layer.set(width, height, new int[width * height]);
        }
        // whatever was in hand stays put and is overwritten a pixel at a time, which is what
        // ci_DrawWeapon does: it copies sv_ItemBuf into sv_Weapon, it does not clear first
        return true;
    }
}
