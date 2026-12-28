package fr.eloane.citadel.game;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import fr.eloane.citadel.core.GfxLayout;
import fr.eloane.citadel.core.Level;

/**
 * Turns a {@link Level} into what {@link LevelView} draws: quads batched by picture, and
 * camera-facing sprites.
 *
 * One grid cell is one world unit and walls are one unit tall, so the level spans 64 x 64 units
 * in the XZ plane with Y up. The engine's N/E/S/W map onto +Z/+X/-Z/-X, which follows from
 * rm_FixDoor stepping N to the cell at +512 bytes, i.e. the next row.
 *
 * Wall faces are emitted per cell and oriented to be seen from inside that cell, so the two sides
 * of a shared wall are two back to back quads and each cell keeps its own texture. Back face
 * culling means only one of the pair is ever drawn.
 *
 * Quads are batched by texture, which gives at most 27 wall draw calls for a whole level.
 */
final class LevelGeometry {

    /**
     * Quads that share a picture: x, y, z, u, v for each corner of two triangles. A door is a
     * batch of its own, so it can slide ({@link #lift}) without touching the others; the
     * animated wall and plaque change picture in place.
     */
    static final class Batch {
        String group;
        int index;
        /** A blood stain or a plaque: drawn over the wall it sits on, its clear pixels skipped. */
        final boolean decal;
        final float[] vertices;
        /** How far up a door has slid. */
        float lift;

        Batch(String group, int index, boolean decal, float[] vertices) {
            this.group = group;
            this.index = index;
            this.decal = decal;
            this.vertices = vertices;
        }
    }

    /** A sprite that turns to face the camera, as the engine's scaled sprites do. */
    static final class Billboard {
        final String group;
        int index;
        final float x;
        final float centreY;
        final float z;
        final float w;
        final float h;

        Billboard(String group, int index, float x, float centreY, float z, float w, float h) {
            this.group = group;
            this.index = index;
            this.x = x;
            this.centreY = centreY;
            this.z = z;
            this.w = w;
            this.h = h;
        }
    }

    /** Edge of one cell, in world units. */
    static final float CELL = 1f;
    /** Wall height, in world units. */
    static final float WALL_H = 1f;
    /** How far a decal sits in front of the face it is drawn on, to keep it out of the z-fight. */
    private static final float DECAL_INSET = 0.002f;

    private final Level level;
    private final Assets assets;
    private final int complex;

    LevelGeometry(Level level, Assets assets, int complex) {
        this.level = level;
        this.assets = assets;
        this.complex = complex;
    }

    int complex() {
        return complex;
    }

    /** A picture of the level's complex, or null. */
    Assets.Sprite sprite(String group, int index) {
        return assets.sprite(complex, group, index);
    }

    /** Walls, doors, floor and ceiling, then the decals: the order they are drawn in. */
    private final List<Batch> batches = new ArrayList<Batch>();
    /** Columns, corpses and items: everything that stands still. */
    private final List<Billboard> fixed = new ArrayList<Billboard>();
    /** Enemies and shots, refilled every frame. */
    private final List<Billboard> moving = new ArrayList<Billboard>();
    /** Bumped by every build, so the view knows to send the batches again. */
    private int revision;

    List<Batch> batches() {
        return batches;
    }

    List<Billboard> fixed() {
        return fixed;
    }

    List<Billboard> moving() {
        return moving;
    }

    int revision() {
        return revision;
    }

    /** Door faces, keyed by {@link #faceKey}, animated rather than rebuilt. */
    private final Map<Integer, Batch> doorFaces = new HashMap<Integer, Batch>();
    /** The texture each door face had when shut, so a rebuild does not pick up its open value. */
    private final Map<Integer, Integer> doorTextures = new HashMap<Integer, Integer>();

    static int faceKey(int x, int y, int dir) {
        return ((y * Level.GRID + x) << 2) | dir;
    }

    void build() {
        batches.clear();
        fixed.clear();
        moving.clear();
        doorFaces.clear();
        animatedColumns.clear();
        animatedWall = null;
        animatedPlaque = null;
        shownPhase = -1;
        List<Batch> decals = new ArrayList<Batch>();
        buildWalls(decals);
        buildFloorAndCeiling(reachableCells());
        batches.addAll(decals);
        buildSprites();
        revision++;
    }

    /** Re-runs the whole build in place, after a trigger has changed a wall, item or column. */
    void rebuild() {
        build();
    }

    /**
     * Slides each door up into the ceiling as far as the rules say it is open. The original
     * redraws a partially open door in place (oc_DrawOpen), from one texture per door type that
     * every face holding the animating value shares; a vertical slide is the natural 3D
     * equivalent and needs no new mesh. Asking per face covers the automatic channels, the
     * priority doors switches and cards queue, and doors a channel left behind open or half way.
     */
    void syncDoors(fr.eloane.citadel.core.GameState game) {
        for (Map.Entry<Integer, Batch> e : doorFaces.entrySet()) {
            int key = e.getKey();
            int dir = key & 3;
            int cell = key >> 2;
            e.getValue().lift = game.doorOpenFraction(cell % Level.GRID, cell / Level.GRID, dir) * WALL_H;
        }
    }

    /**
     * The enemies and the objects in flight, rebuilt each frame since they are few and
     * short-lived.
     */
    void syncMoving(fr.eloane.citadel.core.GameState game) {
        moving.clear();
        syncEnemies(game);
        syncProjectiles(game);
    }

    /**
     * Draws the contents of the object table.
     *
     * The sprites are 16x16, four by four in each of tiles 70 and 71, which is 32 of them. Which
     * one belongs to which projectile type is picked by eye rather than read off the offset table,
     * whose ordering has not been worked out; the sizes are certain, the pairing is not.
     */
    private void syncProjectiles(fr.eloane.citadel.core.GameState game) {
        for (fr.eloane.citadel.core.Projectile p : game.projectiles()) {
            int sprite = spriteFor(p);
            if (!assets.exists(complex, "object", sprite)) {
                continue;
            }
            float size = (p.type == fr.eloane.citadel.core.Projectile.EXPLOSION) ? 0.5f : 0.25f;
            addSpriteAt(moving, "object", sprite,
                    p.x / (float) Level.CELL_UNITS, p.y / (float) Level.CELL_UNITS,
                    size, size, WALL_H / 2f);
        }
    }

    private static int spriteFor(fr.eloane.citadel.core.Projectile p) {
        switch (p.type) {
            case fr.eloane.citadel.core.Projectile.FIREBALL:  return 20 + (p.anim & 1);
            case fr.eloane.citadel.core.Projectile.ELECTRIC:  return 4 + (p.anim & 1);
            case fr.eloane.citadel.core.Projectile.ROCKET:    return 16 + (p.anim & 1);
            case fr.eloane.citadel.core.Projectile.EXPLOSION: return 24;
            case fr.eloane.citadel.core.Projectile.DISCHARGE: return 8;
            default:                                return 0;
        }
    }

    /** Cells holding an animated column, and the billboard showing each one. */
    private final Map<Integer, Billboard> animatedColumns = new HashMap<Integer, Billboard>();
    /** Every face using the one animated wall texture, batched into a single mesh. */
    private Batch animatedWall;
    /** Likewise for the KEEP OUT sign, the one plaque sv_DoAnims touches. */
    private Batch animatedPlaque;
    private int shownPhase = -1;

    /**
     * sv_DoAnims: once per pass of MAIN_LOOP the engine rewrites a few offset-table entries, so
     * the same cell draws a different sprite. Torches gutter, screens flicker. Two frames for the
     * one animated wall, four for each animated column.
     */
    void syncAnimations(fr.eloane.citadel.core.GameState game) {
        int phase = game.animPhase();
        if (phase == shownPhase) {
            return;
        }
        shownPhase = phase;

        for (Map.Entry<Integer, Billboard> e : animatedColumns.entrySet()) {
            int cell = e.getKey();
            int still = GfxLayout.spriteIndexFor(
                    level.column(cell % Level.GRID, cell / Level.GRID));
            int sprite = GfxLayout.columnSprite(still, phase);
            if (assets.exists(complex, "column", sprite)) {
                e.getValue().index = sprite;
            }
        }
        int wall = GfxLayout.wallSprite(GfxLayout.ANIMATED_WALL_SPRITE, phase);
        if (animatedWall != null && assets.exists(complex, "wall", wall)) {
            animatedWall.index = wall;
        }
        int plaque = GfxLayout.plaqueSprite(GfxLayout.ANIMATED_PLAQUE_SPRITE, phase);
        if (animatedPlaque != null && assets.exists(complex, "blood", plaque)) {
            animatedPlaque.index = plaque;
        }
    }

    // --------------------------------------------------------------- walls

    private void buildWalls(List<Batch> decals) {
        Map<Integer, QuadBatch> byTexture = new HashMap<Integer, QuadBatch>();
        QuadBatch animated = new QuadBatch();
        int animatedFaces = 0;
        Map<Integer, QuadBatch> byStain = new HashMap<Integer, QuadBatch>();
        Map<Integer, QuadBatch> byPlaque = new HashMap<Integer, QuadBatch>();
        for (int y = 0; y < Level.GRID; y++) {
            for (int x = 0; x < Level.GRID; x++) {
                for (int d = 0; d < 4; d++) {
                    int tex = level.wallSprite(x, y, d);
                    int key = faceKey(x, y, d);
                    Integer remembered = doorTextures.get(key);
                    if (remembered != null) {
                        // a known door: always drawn shut, then slid open by syncDoors
                        addDoorFace(x, y, d, remembered);
                        continue;
                    }
                    if (tex < 0) {
                        continue;
                    }
                    if (level.doorState(x, y, d) != Level.DoorState.NONE) {
                        doorTextures.put(key, tex);
                        addDoorFace(x, y, d, tex);
                        continue;
                    }
                    // dr_AddBlood: bits 6..7 of the wall byte, less one, pick one of three
                    // 64x64 decals. The engine composites them onto a scratch copy of the wall
                    // texture; here they are a quad a whisker in front of the face, which comes
                    // out the same and costs one draw call per stain for a whole level.
                    int stain = level.wallBlood(x, y, d);
                    if (stain != 0) {
                        QuadBatch decal = byStain.get(stain);
                        if (decal == null) {
                            decal = new QuadBatch();
                            byStain.put(stain, decal);
                        }
                        addWallFace(decal, x, y, d, level.wallMirrored(x, y, d), DECAL_INSET);
                    }
                    // dr_AddTables: the 2-bit plaque value picks sv_BloodOffsets entry n + 2,
                    // a card reader with a red or a green lamp, or a KEEP OUT sign
                    int plaque = level.wallPlaque(x, y, d);
                    if (plaque != 0) {
                        int sprite = GfxLayout.plaqueSpriteFor(plaque);
                        QuadBatch b = byPlaque.get(sprite);
                        if (b == null) {
                            b = new QuadBatch();
                            byPlaque.put(sprite, b);
                        }
                        addPlaqueFace(b, x, y, d, level.wallMirrored(x, y, d));
                    }
                    if (tex == GfxLayout.ANIMATED_WALL_SPRITE) {
                        // one mesh for all of them, so the phase is one material swap a pass
                        addWallFace(animated, x, y, d, level.wallMirrored(x, y, d));
                        animatedFaces++;
                        continue;
                    }
                    QuadBatch batch = byTexture.get(tex);
                    if (batch == null) {
                        batch = new QuadBatch();
                        byTexture.put(tex, batch);
                    }
                    addWallFace(batch, x, y, d, level.wallMirrored(x, y, d));
                }
            }
        }

        for (Map.Entry<Integer, QuadBatch> e : byTexture.entrySet()) {
            int tex = e.getKey();
            batches.add(new Batch("wall", assets.exists(complex, "wall", tex) ? tex : 0, false,
                    e.getValue().vertices()));
        }

        for (Map.Entry<Integer, QuadBatch> e : byStain.entrySet()) {
            int sprite = GfxLayout.spriteIndexFor(e.getKey());
            if (!assets.exists(complex, "blood", sprite)) {
                continue;
            }
            decals.add(new Batch("blood", sprite, true, e.getValue().vertices()));
        }

        for (Map.Entry<Integer, QuadBatch> e : byPlaque.entrySet()) {
            int sprite = e.getKey();
            if (!assets.exists(complex, "blood", sprite)) {
                continue;
            }
            Batch b = new Batch("blood", sprite, true, e.getValue().vertices());
            decals.add(b);
            if (sprite == GfxLayout.ANIMATED_PLAQUE_SPRITE) {
                animatedPlaque = b;
            }
        }

        if (animatedFaces > 0) {
            animatedWall = new Batch("wall", GfxLayout.ANIMATED_WALL_SPRITE, false,
                    animated.vertices());
            batches.add(animatedWall);
        }
    }

    /** A door face gets its own batch so it can slide without touching any other. */
    private void addDoorFace(int x, int y, int dir, int texture) {
        QuadBatch batch = new QuadBatch();
        addWallFace(batch, x, y, dir, level.wallMirrored(x, y, dir));
        Batch b = new Batch("wall", assets.exists(complex, "wall", texture) ? texture : 0, false,
                batch.vertices());
        batches.add(b);
        doorFaces.put(faceKey(x, y, dir), b);
    }

    /**
     * Emits the face of cell (cx, cy) in direction d, wound so its normal points back into the
     * cell. The two ground corners a and b run anticlockwise seen from above, which makes the
     * winding below produce the right normal for all four directions.
     */
    private void addWallFace(QuadBatch batch, int cx, int cy, int d, boolean mirrored) {
        addWallFace(batch, cx, cy, d, mirrored, 0f);
    }

    /** {@code inset} lifts the quad off the face into the cell, for a decal drawn over it. */
    private void addWallFace(QuadBatch batch, int cx, int cy, int d, boolean mirrored,
                             float inset) {
        float[] c = faceCorners(cx, cy, d, inset);
        batch.addQuad(
                c[0], WALL_H, c[1],
                c[2], WALL_H, c[3],
                c[2], 0f, c[3],
                c[0], 0f, c[1],
                mirrored);
    }

    /** The two ground corners of a face, anticlockwise seen from above, as {ax, az, bx, bz}. */
    private static float[] faceCorners(int cx, int cy, int d, float inset) {
        float x0 = cx * CELL, x1 = (cx + 1) * CELL;
        float z0 = cy * CELL, z1 = (cy + 1) * CELL;
        switch (d) {
            case 0:  return new float[]{x1, z1 - inset, x0, z1 - inset}; // N, +Z
            case 1:  return new float[]{x1 - inset, z0, x1 - inset, z1}; // E, +X
            case 2:  return new float[]{x0, z0 + inset, x1, z0 + inset}; // S, -Z
            default: return new float[]{x0 + inset, z1, x0 + inset, z0}; // W, -X
        }
    }

    /**
     * A plaque, drawn over the middle of the face.
     *
     * AT_loop2 writes 32 columns of 32 bytes starting at offset 1056 into the 64x64 tile, and
     * 1056 is {@code 16*65 + 16}: dead centre, so the plaque covers the middle half of the face
     * in both directions.
     */
    private void addPlaqueFace(QuadBatch batch, int cx, int cy, int d, boolean mirrored) {
        float[] c = faceCorners(cx, cy, d, DECAL_INSET);
        float ax = c[0] + 0.25f * (c[2] - c[0]);
        float az = c[1] + 0.25f * (c[3] - c[1]);
        float bx = c[0] + 0.75f * (c[2] - c[0]);
        float bz = c[1] + 0.75f * (c[3] - c[1]);
        batch.addQuad(
                ax, 0.75f * WALL_H, az,
                bx, 0.75f * WALL_H, bz,
                bx, 0.25f * WALL_H, bz,
                ax, 0.25f * WALL_H, az,
                mirrored);
    }

    // ---------------------------------------------------- floor and ceiling

    private void buildFloorAndCeiling(boolean[] reachable) {
        QuadBatch floor = new QuadBatch();
        QuadBatch ceiling = new QuadBatch();
        for (int y = 0; y < Level.GRID; y++) {
            for (int x = 0; x < Level.GRID; x++) {
                if (!reachable[x + y * Level.GRID]) {
                    continue;
                }
                float x0 = x * CELL, x1 = (x + 1) * CELL;
                float z0 = y * CELL, z1 = (y + 1) * CELL;
                // floor, normal +Y
                floor.addQuad(x0, 0f, z0, x1, 0f, z0, x1, 0f, z1, x0, 0f, z1, false);
                // ceiling, normal -Y: same corners, reversed
                ceiling.addQuad(x0, WALL_H, z1, x1, WALL_H, z1, x1, WALL_H, z0, x0, WALL_H, z0, false);
            }
        }

        batches.add(new Batch("wall", Level.FLOOR_TEXTURE, false, floor.vertices()));
        batches.add(new Batch("wall", Level.CEILING_TEXTURE, false, ceiling.vertices()));
    }

    /**
     * Flood fills the cells the player can stand in, so floors and ceilings are only built where
     * the level actually exists rather than across the whole 64 x 64 grid.
     *
     * Doors count as passable because they open during play. Seeds are the spawn, the exit, both
     * ends of every teleport and every enemy position, which between them cover the pockets that
     * are only reachable by teleport.
     */
    private boolean[] reachableCells() {
        boolean[] seen = new boolean[Level.GRID * Level.GRID];
        Deque<int[]> queue = new ArrayDeque<int[]>();
        seed(queue, seen, level.spawnCellX, level.spawnCellY);
        seed(queue, seen, level.exitCellX, level.exitCellY);
        for (Level.Teleport t : level.teleports()) {
            seed(queue, seen, t.fromX, t.fromY);
            seed(queue, seen, t.toX, t.toY);
        }
        for (Level.EnemySpawn e : level.enemySpawns()) {
            seed(queue, seen, e.cellX(), e.cellY());
        }
        for (Level.Trigger t : level.triggers()) {
            seed(queue, seen, t.cellX, t.cellY);
        }

        while (!queue.isEmpty()) {
            int[] c = queue.poll();
            for (int d = 0; d < 4; d++) {
                if (level.hasWall(c[0], c[1], d)
                        && level.doorState(c[0], c[1], d) == Level.DoorState.NONE) {
                    continue;
                }
                seed(queue, seen, c[0] + Level.DX[d], c[1] + Level.DY[d]);
            }
        }
        return seen;
    }

    private static void seed(Deque<int[]> queue, boolean[] seen, int x, int y) {
        if (!Level.inside(x, y) || seen[x + y * Level.GRID]) {
            return;
        }
        seen[x + y * Level.GRID] = true;
        queue.add(new int[]{x, y});
    }

    // ------------------------------------------------------------- sprites

    /**
     * Columns, items, corpses and enemies, as camera facing quads. The engine draws these as
     * scaled sprites rather than geometry, so a billboard is the faithful equivalent.
     */
    private void buildSprites() {
        for (int y = 0; y < Level.GRID; y++) {
            for (int x = 0; x < Level.GRID; x++) {
                int col = level.column(x, y);
                if (col != 0) {
                    addColumn(x, y, col);
                }
                // dr_checkDEAD: the top bits of byte 5, column sprite 24 + n, always drawn down
                int corpse = level.corpse(x, y);
                if (corpse != 0) {
                    addSprite("column", GfxLayout.spriteIndexFor(24 + corpse),
                            x, y, 0.6f, WALL_H / 2f, WALL_H * 0.25f);
                }
                int item = level.item(x, y);
                if (item != 0) {
                    // dr_checkITEM: bit 5 stands the item half a wall higher, on a table
                    float centre = level.itemRaised(x, y) ? 0.25f + WALL_H / 2f : 0.25f;
                    addSprite("item", GfxLayout.spriteIndexFor(item),
                            x, y, 0.5f, 0.5f, centre);
                }
            }
        }
    }

    /**
     * Positions one billboard per enemy still in the table and picks its frame as dr_DrawEnemy
     * does: sv_EnemyDirTab while walking, so an enemy walking away shows its back, and the state
     * counter / 4 otherwise, which is how shooting, recoil, burning and falling are animated.
     * Once one is gone its corpse is part of the level geometry instead.
     */
    private void syncEnemies(fr.eloane.citadel.core.GameState game) {
        for (fr.eloane.citadel.core.Enemy e : game.enemies()) {
            if (e.isGone()) {
                continue;
            }
            String group = (e.species == 0) ? "enemy1" : "enemy2";
            int frame = e.frame(game.angle, game.walkPhase());
            if (!assets.exists(complex, group, frame)) {
                frame = 0;
            }
            if (!assets.exists(complex, group, frame)) {
                continue;
            }
            moving.add(new Billboard(group, frame,
                    e.x / (float) Level.CELL_UNITS, 0.45f, e.y / (float) Level.CELL_UNITS, 0.5f, 0.9f));
        }
    }

    private void addColumn(int x, int y, int cellValue) {
        int sprite = GfxLayout.spriteIndexFor(cellValue);
        GfxLayout.ColumnKind kind = GfxLayout.columnKind(cellValue);
        Billboard g;
        switch (kind) {
            case FULL:
                g = addSprite("column", sprite, x, y, 0.6f, WALL_H, WALL_H / 2f);
                break;
            case RAISED:
                g = addSprite("column", sprite, x, y, 0.6f, WALL_H / 2f, WALL_H * 0.75f);
                break;
            default:
                g = addSprite("column", sprite, x, y, 0.6f, WALL_H / 2f, WALL_H * 0.25f);
                break;
        }
        if (g != null && GfxLayout.isAnimatedColumnSprite(sprite)) {
            animatedColumns.put(x + y * Level.GRID, g);
        }
    }

    private Billboard addSprite(String group, int sprite, int cx, int cy,
                                float w, float h, float centreY) {
        return addSpriteAt(fixed, group, sprite, cx + 0.5f, cy + 0.5f, w, h, centreY);
    }

    private Billboard addSpriteAt(List<Billboard> into, String group, int sprite, float wx, float wz,
                                  float w, float h, float centreY) {
        if (sprite < 0 || !assets.exists(complex, group, sprite)) {
            return null;
        }
        Billboard b = new Billboard(group, sprite, wx, centreY, wz, w, h);
        into.add(b);
        return b;
    }

    // ------------------------------------------------------------ batching

    /** Accumulates quads into one run of triangles. */
    private static final class QuadBatch {
        private float[] data = new float[6 * 5 * 16];
        private int size;

        /** Corners in order: top-a, top-b, bottom-b, bottom-a. */
        void addQuad(float ax, float ay, float az,
                     float bx, float by, float bz,
                     float cx, float cy, float cz,
                     float dx, float dy, float dz,
                     boolean mirrored) {
            float u0 = mirrored ? 1f : 0f;
            float u1 = mirrored ? 0f : 1f;
            // the winding jME was given, (a, d, c) and (a, c, b): front faces anticlockwise
            put(ax, ay, az, u0, 0f);
            put(dx, dy, dz, u0, 1f);
            put(cx, cy, cz, u1, 1f);
            put(ax, ay, az, u0, 0f);
            put(cx, cy, cz, u1, 1f);
            put(bx, by, bz, u1, 0f);
        }

        private void put(float x, float y, float z, float u, float v) {
            if (size + 5 > data.length) {
                data = java.util.Arrays.copyOf(data, data.length * 2);
            }
            data[size++] = x;
            data[size++] = y;
            data[size++] = z;
            data[size++] = u;
            data[size++] = v;
        }

        float[] vertices() {
            return java.util.Arrays.copyOf(data, size);
        }
    }
}
