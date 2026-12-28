package fr.eloane.citadel.game;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import fr.eloane.citadel.core.ChaosTable;

import fr.eloane.kit.display.Gl;
import fr.eloane.kit.display.RenderTarget;

/**
 * Draws a level with OpenGL, through the studio's kit: the same code on a computer and on a
 * phone (GL 2.1 or GLES 2).
 *
 * The 3D goes into a picture of its own, so that the frame a teleport leaves behind can be kept
 * whole for {@link Dissolve} — the two pictures simply change places. Then that picture, the
 * held one eaten away through the dissolve's mask, and the {@link Layer}s on top are laid into
 * the kit's picture.
 *
 * What was jMonkeyEngine's is done here as it did it: unshaded, nearest-filtered pictures, walls
 * culled from behind, sprites cut out where their alpha is under a half and turned to face the
 * screen, a 70 degree vertical field of view.
 */
final class LevelView {

    private static final float FOV_Y = 70f;
    private static final float NEAR = 0.02f;
    private static final float FAR = 100f;

    private static final String WORLD_VERTEX = """
            uniform mat4 uMvp;
            uniform float uLift;
            attribute vec3 aPos;
            attribute vec2 aUv;
            varying vec2 vUv;
            void main() {
                vUv = aUv;
                gl_Position = uMvp * vec4(aPos + vec3(0.0, uLift, 0.0), 1.0);
            }
            """;

    private static final String WORLD = """
            uniform sampler2D uTex;
            uniform float uCut;
            varying vec2 vUv;
            void main() {
                vec4 c = texture2D(uTex, vUv);
                if (c.a < uCut) {
                    discard;
                }
                gl_FragColor = vec4(c.rgb, 1.0);
            }
            """;

    /** A rectangle of the screen, given as {@code (left, top, right, bottom)} in clip space. */
    private static final String FLAT_VERTEX = """
            uniform vec4 uRect;
            uniform float uFlip;
            attribute vec2 aPos;
            varying vec2 vUv;
            varying vec2 vMaskUv;
            void main() {
                vMaskUv = aPos;
                vUv = vec2(aPos.x, mix(aPos.y, 1.0 - aPos.y, uFlip));
                gl_Position = vec4(mix(uRect.x, uRect.z, aPos.x), mix(uRect.y, uRect.w, aPos.y), 0.0, 1.0);
            }
            """;

    private static final String FLAT = """
            uniform sampler2D uTex;
            uniform sampler2D uMask;
            uniform float uMasked;
            varying vec2 vUv;
            varying vec2 vMaskUv;
            void main() {
                if (uMasked > 0.5 && texture2D(uMask, vMaskUv).a < 0.5) {
                    discard;
                }
                gl_FragColor = texture2D(uTex, vUv);
            }
            """;

    private int world;
    private int uWorldMvp;
    private int uWorldLift;
    private int uWorldCut;
    private int flat;
    private int uFlatRect;
    private int uFlatFlip;
    private int uFlatMasked;
    private int unitQuad;
    private int spriteBuffer;
    private int black;
    private int maskTexture;
    private int maskRevision = -1;

    private RenderTarget scene = new RenderTarget();
    private RenderTarget held = new RenderTarget();

    /** Pictures of the complex being shown, by "group/index". */
    private final Map<String, Integer> textures = new HashMap<>();
    private int texturesComplex = -1;
    /** One buffer per batch, sent again whenever the geometry is rebuilt. */
    private final List<int[]> meshes = new ArrayList<>();
    private LevelGeometry meshesOf;
    private int meshesRevision = -1;
    /** Each layer's texture: id, revision sent, width, height. */
    private final Map<Layer, int[]> layerTextures = new IdentityHashMap<>();
    private FloatBuffer spriteVertices = FloatBuffer.allocate(0);
    private ByteBuffer scratch;

    /** The billboards of a frame, sorted by texture so that each texture is one draw call. */
    private final List<LevelGeometry.Billboard> sprites = new ArrayList<>();
    private int[] spriteTextures = new int[0];
    private final float[] corner = new float[12];

    /** Not in the kit's {@code Gl}: sharp up close, the nearest level of detail blended far away. */
    private static final int GL_NEAREST_MIPMAP_LINEAR = 0x2702;

    /** The context is new: every id from before is gone. */
    void glInit(Gl gl) {
        world = gl.program(WORLD_VERTEX, WORLD, "aPos", "aUv");
        uWorldMvp = gl.glGetUniformLocation(world, "uMvp");
        uWorldLift = gl.glGetUniformLocation(world, "uLift");
        uWorldCut = gl.glGetUniformLocation(world, "uCut");
        gl.glUseProgram(world);
        gl.glUniform1i(gl.glGetUniformLocation(world, "uTex"), 0);
        flat = gl.program(FLAT_VERTEX, FLAT, "aPos");
        uFlatRect = gl.glGetUniformLocation(flat, "uRect");
        uFlatFlip = gl.glGetUniformLocation(flat, "uFlip");
        uFlatMasked = gl.glGetUniformLocation(flat, "uMasked");
        gl.glUseProgram(flat);
        gl.glUniform1i(gl.glGetUniformLocation(flat, "uTex"), 0);
        gl.glUniform1i(gl.glGetUniformLocation(flat, "uMask"), 1);
        gl.glUseProgram(0);

        unitQuad = gl.glGenBuffer();
        gl.glBindBuffer(Gl.GL_ARRAY_BUFFER, unitQuad);
        gl.glBufferData(Gl.GL_ARRAY_BUFFER, floats(new float[] {0, 0, 1, 0, 0, 1, 1, 1}), Gl.GL_STATIC_DRAW);
        spriteBuffer = gl.glGenBuffer();
        gl.glBindBuffer(Gl.GL_ARRAY_BUFFER, 0);
        black = upload(gl, 0, 1, 1, new int[] {0xff000000}, false);
        maskTexture = 0;
        maskRevision = -1;

        textures.clear();
        texturesComplex = -1;
        meshes.clear();
        meshesOf = null;
        meshesRevision = -1;
        layerTextures.clear();
        scene.forget();
        held.forget();
    }

    /**
     * Draws the level seen from {@code eye} along {@code look}, then the dissolve and the layers.
     *
     * @param aspect the shape the picture is shown at, width over height
     */
    void render(Gl gl, int width, int height, LevelGeometry geometry, float[] eye, float[] look,
                float aspect, Dissolve dissolve, List<Layer> layers) {
        int target = gl.glGetInteger(Gl.GL_FRAMEBUFFER_BINDING);
        if (geometry != null) {
            scene.bind(gl, width, height);
            drawWorld(gl, geometry, eye, look, aspect);
            scene.unbind(gl);
        }
        boolean justHeld = false;
        if (dissolve != null && dissolve.wantsCapture() && geometry != null) {
            // this frame is the one to keep: it changes places with the live one
            RenderTarget t = scene;
            scene = held;
            held = t;
            dissolve.captured();
            justHeld = true;
        }

        gl.glBindFramebuffer(Gl.GL_FRAMEBUFFER, target);
        gl.glViewport(0, 0, width, height);
        gl.glDisable(Gl.GL_DEPTH_TEST);
        gl.glDisable(Gl.GL_CULL_FACE);
        gl.glUseProgram(flat);
        gl.glUniform1f(uFlatMasked, 0);
        bindQuad(gl);
        if (geometry != null) {
            RenderTarget live = justHeld ? held : scene;
            draw(gl, live.texture(), 0, 0, Layer.SCREEN_W, Layer.SCREEN_H, true);
        }
        if (dissolve != null && dissolve.hasBackdrop()) {
            draw(gl, black, 0, 0, Layer.SCREEN_W, Layer.SCREEN_H, false);
        }
        if (dissolve != null && dissolve.isRunning() && held.texture() != 0) {
            if (maskTexture == 0 || maskRevision != dissolve.maskRevision()) {
                maskTexture = upload(gl, maskTexture, ChaosTable.COLUMNS, ChaosTable.ROW_PAIRS,
                        dissolve.mask(), false);
                maskRevision = dissolve.maskRevision();
            }
            gl.glActiveTexture(Gl.GL_TEXTURE1);
            gl.glBindTexture(Gl.GL_TEXTURE_2D, maskTexture);
            gl.glActiveTexture(Gl.GL_TEXTURE0);
            gl.glUniform1f(uFlatMasked, 1);
            draw(gl, held.texture(), 0, 0, Layer.SCREEN_W, Layer.SCREEN_H, true);
            gl.glUniform1f(uFlatMasked, 0);
        }
        gl.glEnable(Gl.GL_BLEND);
        gl.glBlendFunc(Gl.GL_SRC_ALPHA, Gl.GL_ONE_MINUS_SRC_ALPHA);
        for (Layer layer : layers) {
            if (layer != null && layer.visible) {
                draw(gl, texture(gl, layer), layer.x, layer.y, layer.x + layer.w, layer.y + layer.h, false);
            }
        }
        gl.glDisable(Gl.GL_BLEND);
        gl.glDisableVertexAttribArray(0);
        gl.glBindBuffer(Gl.GL_ARRAY_BUFFER, 0);
        gl.glUseProgram(0);
    }

    // ------------------------------------------------------------------ the world

    private void drawWorld(Gl gl, LevelGeometry geometry, float[] eye, float[] look, float aspect) {
        sendMeshes(gl, geometry);
        float[] view = lookAt(eye, look);
        float[] mvp = multiply(perspective(FOV_Y, aspect, NEAR, FAR), view);

        gl.glEnable(Gl.GL_DEPTH_TEST);
        gl.glDepthFunc(Gl.GL_LEQUAL);
        gl.glDepthMask(true);
        gl.glEnable(Gl.GL_CULL_FACE);
        gl.glCullFace(Gl.GL_BACK);
        gl.glFrontFace(Gl.GL_CCW);
        gl.glUseProgram(world);
        gl.glUniformMatrix4fv(uWorldMvp, mvp);
        gl.glActiveTexture(Gl.GL_TEXTURE0);
        gl.glEnableVertexAttribArray(0);
        gl.glEnableVertexAttribArray(1);

        // walls, doors, floor and ceiling; then the decals over them, which the walls' depth
        // lets through since they sit a whisker in front
        List<LevelGeometry.Batch> batches = geometry.batches();
        for (int pass = 0; pass < 2; pass++) {
            boolean decals = pass == 1;
            gl.glDepthMask(!decals);
            gl.glUniform1f(uWorldCut, decals ? 0.5f : 0f);
            for (int i = 0; i < batches.size() && i < meshes.size(); i++) {
                LevelGeometry.Batch b = batches.get(i);
                if (b.decal != decals) {
                    continue;
                }
                int tex = picture(gl, geometry, b.group, b.index);
                if (tex == 0) {
                    continue;
                }
                int[] mesh = meshes.get(i);
                gl.glBindTexture(Gl.GL_TEXTURE_2D, tex);
                gl.glUniform1f(uWorldLift, b.lift);
                gl.glBindBuffer(Gl.GL_ARRAY_BUFFER, mesh[0]);
                gl.glVertexAttribPointer(0, 3, Gl.GL_FLOAT, false, 20, 0);
                gl.glVertexAttribPointer(1, 2, Gl.GL_FLOAT, false, 20, 12);
                gl.glDrawArrays(Gl.GL_TRIANGLES, 0, mesh[1]);
            }
        }
        gl.glDepthMask(true);
        gl.glUniform1f(uWorldLift, 0);

        // the sprites face the screen: the camera's right and up, as jME's BillboardControl. They
        // are cut out (alpha test) rather than blended, so their order does not matter: sorted by
        // texture, each texture is drawn in one call
        gl.glDisable(Gl.GL_CULL_FACE);
        gl.glUniform1f(uWorldCut, 0.5f);
        float[] right = {view[0], view[4], view[8]};
        float[] up = {view[1], view[5], view[9]};
        sprites.clear();
        sprites.addAll(geometry.fixed());
        sprites.addAll(geometry.moving());
        int n = sprites.size();
        if (spriteTextures.length < n) {
            spriteTextures = new int[Math.max(n, 2 * spriteTextures.length)];
        }
        for (int i = 0; i < n; i++) {
            LevelGeometry.Billboard b = sprites.get(i);
            spriteTextures[i] = picture(gl, geometry, b.group, b.index);
        }
        sortByTexture(n);
        int floats = n * 6 * 5;
        if (spriteVertices.capacity() < floats) {
            spriteVertices = ByteBuffer.allocateDirect(floats * 8).order(ByteOrder.nativeOrder()).asFloatBuffer();
        }
        spriteVertices.clear();
        for (int i = 0; i < n; i++) {
            corners(sprites.get(i), right, up);
        }
        spriteVertices.flip();
        gl.glBindBuffer(Gl.GL_ARRAY_BUFFER, spriteBuffer);
        gl.glBufferData(Gl.GL_ARRAY_BUFFER, spriteVertices, Gl.GL_STREAM_DRAW);
        gl.glVertexAttribPointer(0, 3, Gl.GL_FLOAT, false, 20, 0);
        gl.glVertexAttribPointer(1, 2, Gl.GL_FLOAT, false, 20, 12);
        for (int i = 0; i < n; ) {
            int tex = spriteTextures[i];
            int j = i + 1;
            while (j < n && spriteTextures[j] == tex) {
                j++;
            }
            if (tex != 0) {
                gl.glBindTexture(Gl.GL_TEXTURE_2D, tex);
                gl.glDrawArrays(Gl.GL_TRIANGLES, i * 6, (j - i) * 6);
            }
            i = j;
        }
        gl.glDisableVertexAttribArray(0);
        gl.glDisableVertexAttribArray(1);
        gl.glBindBuffer(Gl.GL_ARRAY_BUFFER, 0);
        gl.glDisable(Gl.GL_DEPTH_TEST);
    }

    /** Insertion sort of the frame's billboards by texture; there are a few dozen, mostly in order. */
    private void sortByTexture(int n) {
        for (int i = 1; i < n; i++) {
            int t = spriteTextures[i];
            LevelGeometry.Billboard b = sprites.get(i);
            int j = i - 1;
            while (j >= 0 && spriteTextures[j] > t) {
                spriteTextures[j + 1] = spriteTextures[j];
                sprites.set(j + 1, sprites.get(j));
                j--;
            }
            spriteTextures[j + 1] = t;
            sprites.set(j + 1, b);
        }
    }

    /** Two triangles centred on the sprite, the top row of its picture at the top. */
    private void corners(LevelGeometry.Billboard b, float[] right, float[] up) {
        float hw = b.w / 2f;
        float hh = b.h / 2f;
        // top left, top right, bottom right, bottom left
        for (int k = 0; k < 4; k++) {
            float sx = (k == 0 || k == 3 ? -1 : 1) * hw;
            float sy = (k < 2 ? 1 : -1) * hh;
            corner[k * 3] = b.x + right[0] * sx + up[0] * sy;
            corner[k * 3 + 1] = b.centreY + right[1] * sx + up[1] * sy;
            corner[k * 3 + 2] = b.z + right[2] * sx + up[2] * sy;
        }
        vertex(0, 0, 0);
        vertex(3, 0, 1);
        vertex(2, 1, 1);
        vertex(0, 0, 0);
        vertex(2, 1, 1);
        vertex(1, 1, 0);
    }

    private void vertex(int k, float u, float v) {
        spriteVertices.put(corner[k * 3]).put(corner[k * 3 + 1]).put(corner[k * 3 + 2]).put(u).put(v);
    }

    private void sendMeshes(Gl gl, LevelGeometry geometry) {
        if (geometry == meshesOf && geometry.revision() == meshesRevision) {
            return;
        }
        for (int[] m : meshes) {
            gl.glDeleteBuffer(m[0]);
        }
        meshes.clear();
        for (LevelGeometry.Batch b : geometry.batches()) {
            int buffer = gl.glGenBuffer();
            gl.glBindBuffer(Gl.GL_ARRAY_BUFFER, buffer);
            gl.glBufferData(Gl.GL_ARRAY_BUFFER, floats(b.vertices), Gl.GL_STATIC_DRAW);
            meshes.add(new int[] {buffer, b.vertices.length / 5});
        }
        gl.glBindBuffer(Gl.GL_ARRAY_BUFFER, 0);
        meshesOf = geometry;
        meshesRevision = geometry.revision();
    }

    /** A picture of the level's complex, sent once; 0 when it has none. */
    private int picture(Gl gl, LevelGeometry geometry, String group, int index) {
        if (geometry.complex() != texturesComplex) {
            for (int t : textures.values()) {
                gl.glDeleteTexture(t);
            }
            textures.clear();
            texturesComplex = geometry.complex();
        }
        String key = group + "/" + index;
        Integer tex = textures.get(key);
        if (tex == null) {
            Assets.Sprite s = geometry.sprite(group, index);
            tex = s == null ? 0 : upload(gl, 0, s.width, s.height, s.argb, false);
            if (tex != 0 && "wall".equals(group)) {
                // walls, floors and ceilings fill the screen at every distance: without levels of
                // detail, the far ones shimmer at high resolutions. Up close they stay sharp
                gl.glTexParameteri(Gl.GL_TEXTURE_2D, Gl.GL_TEXTURE_MIN_FILTER, GL_NEAREST_MIPMAP_LINEAR);
                gl.glGenerateMipmap(Gl.GL_TEXTURE_2D);
            }
            textures.put(key, tex);
        }
        return tex;
    }

    // ------------------------------------------------------------------ flat pictures

    private void bindQuad(Gl gl) {
        gl.glBindBuffer(Gl.GL_ARRAY_BUFFER, unitQuad);
        gl.glEnableVertexAttribArray(0);
        gl.glVertexAttribPointer(0, 2, Gl.GL_FLOAT, false, 8, 0);
    }

    /** A picture over a rectangle of the 320 by 200 screen; {@code flip} for a rendered one. */
    private void draw(Gl gl, int texture, float x0, float y0, float x1, float y1, boolean flip) {
        gl.glUniform4f(uFlatRect, x0 / Layer.SCREEN_W * 2 - 1, 1 - y0 / Layer.SCREEN_H * 2,
                x1 / Layer.SCREEN_W * 2 - 1, 1 - y1 / Layer.SCREEN_H * 2);
        gl.glUniform1f(uFlatFlip, flip ? 1 : 0);
        gl.glBindTexture(Gl.GL_TEXTURE_2D, texture);
        gl.glDrawArrays(Gl.GL_TRIANGLE_STRIP, 0, 4);
    }

    private int texture(Gl gl, Layer layer) {
        int[] t = layerTextures.get(layer);
        if (t == null) {
            int id = upload(gl, 0, layer.width(), layer.height(), layer.argb(), false);
            layerTextures.put(layer, new int[] {id, layer.revision(), layer.width(), layer.height()});
            return id;
        }
        if (t[1] != layer.revision()) {
            if (t[2] == layer.width() && t[3] == layer.height()) {
                gl.glBindTexture(Gl.GL_TEXTURE_2D, t[0]);
                gl.glTexSubImage2D(Gl.GL_TEXTURE_2D, 0, 0, 0, t[2], t[3], Gl.GL_RGBA, Gl.GL_UNSIGNED_BYTE,
                        rgba(layer.argb(), t[2], t[3]));
            } else {
                upload(gl, t[0], layer.width(), layer.height(), layer.argb(), false);
                t[2] = layer.width();
                t[3] = layer.height();
            }
            t[1] = layer.revision();
        }
        return t[0];
    }

    /**
     * Sends ARGB pixels, the top row first: the top of the picture is v = 0, as the walls' and
     * sprites' coordinates have it. {@code texture} 0 makes a new one.
     */
    private int upload(Gl gl, int texture, int width, int height, int[] argb, boolean repeat) {
        int t = texture != 0 ? texture : gl.glGenTexture();
        gl.glBindTexture(Gl.GL_TEXTURE_2D, t);
        gl.glTexParameteri(Gl.GL_TEXTURE_2D, Gl.GL_TEXTURE_MIN_FILTER, Gl.GL_NEAREST);
        gl.glTexParameteri(Gl.GL_TEXTURE_2D, Gl.GL_TEXTURE_MAG_FILTER, Gl.GL_NEAREST);
        int wrap = repeat ? Gl.GL_REPEAT : Gl.GL_CLAMP_TO_EDGE;
        gl.glTexParameteri(Gl.GL_TEXTURE_2D, Gl.GL_TEXTURE_WRAP_S, wrap);
        gl.glTexParameteri(Gl.GL_TEXTURE_2D, Gl.GL_TEXTURE_WRAP_T, wrap);
        gl.glTexImage2D(Gl.GL_TEXTURE_2D, 0, Gl.GL_RGBA, width, height, 0, Gl.GL_RGBA,
                Gl.GL_UNSIGNED_BYTE, rgba(argb, width, height));
        return t;
    }

    private ByteBuffer rgba(int[] argb, int width, int height) {
        int bytes = width * height * 4;
        if (scratch == null || scratch.capacity() < bytes) {
            scratch = ByteBuffer.allocateDirect(Math.max(bytes, 64 * 1024)).order(ByteOrder.nativeOrder());
        }
        scratch.clear();
        for (int i = 0; i < width * height; i++) {
            int c = argb[i];
            scratch.put((byte) (c >> 16)).put((byte) (c >> 8)).put((byte) c).put((byte) (c >>> 24));
        }
        scratch.flip();
        return scratch;
    }

    // ------------------------------------------------------------------ matrices, column major

    private static float[] perspective(float fovY, float aspect, float n, float f) {
        float t = (float) (1 / Math.tan(Math.toRadians(fovY) / 2));
        return new float[] {
                t / aspect, 0, 0, 0,
                0, t, 0, 0,
                0, 0, (f + n) / (n - f), -1,
                0, 0, 2 * f * n / (n - f), 0};
    }

    /** gluLookAt with +y up: right = look × up, then the true up = right × look. */
    private static float[] lookAt(float[] eye, float[] look) {
        float dl = (float) Math.sqrt(look[0] * look[0] + look[1] * look[1] + look[2] * look[2]);
        float dx = look[0] / dl;
        float dy = look[1] / dl;
        float dz = look[2] / dl;
        float sx = -dz;
        float sz = dx;
        float sl = (float) Math.hypot(sx, sz);
        sx /= sl;
        sz /= sl;
        float sy = 0;
        float ux = sy * dz - sz * dy;
        float uy = sz * dx - sx * dz;
        float uz = sx * dy - sy * dx;
        float ex = eye[0];
        float ey = eye[1];
        float ez = eye[2];
        return new float[] {
                sx, ux, -dx, 0,
                sy, uy, -dy, 0,
                sz, uz, -dz, 0,
                -(sx * ex + sy * ey + sz * ez), -(ux * ex + uy * ey + uz * ez), dx * ex + dy * ey + dz * ez, 1};
    }

    private static float[] multiply(float[] a, float[] b) {
        float[] r = new float[16];
        for (int c = 0; c < 4; c++) {
            for (int row = 0; row < 4; row++) {
                float sum = 0;
                for (int k = 0; k < 4; k++) {
                    sum += a[k * 4 + row] * b[c * 4 + k];
                }
                r[c * 4 + row] = sum;
            }
        }
        return r;
    }

    private static FloatBuffer floats(float[] v) {
        FloatBuffer b = ByteBuffer.allocateDirect(v.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        b.put(v).flip();
        return b;
    }
}
