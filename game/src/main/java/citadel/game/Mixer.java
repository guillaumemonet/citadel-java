package citadel.game;

import java.util.ArrayList;
import java.util.List;

/**
 * The game's mixer, with no dependency: voices (Paula's signed 8 bit samples, or music already
 * rendered to 16 bit mono) added up into 16 bit stereo at {@link #RATE} Hz. A thread of its own
 * ({@link #start}) sends them to the platform's output ({@link SoundOut}), whose blocking write
 * paces the mixing.
 */
final class Mixer {

    static final int RATE = 44_100;
    /** Stereo frames a write: 10 ms. */
    private static final int CHUNK = RATE / 100;

    /** One sound playing, with its volume, balance and loop. */
    static final class Voice {
        private final byte[] bytes;
        private final short[] shorts;
        private final double step;
        private double position;
        private volatile float volume = 1;
        private volatile float pan;
        private volatile boolean loop;
        private volatile boolean playing;

        private Voice(byte[] bytes, short[] shorts, double rate) {
            this.bytes = bytes;
            this.shorts = shorts;
            this.step = rate / RATE;
        }

        /** Linear, 1 is the sample as recorded. */
        Voice volume(float v) {
            volume = Math.max(0, v);
            return this;
        }

        /** -1 hard left, 0 centre, 1 hard right. */
        Voice pan(float p) {
            pan = Math.max(-1, Math.min(1, p));
            return this;
        }

        Voice loop(boolean on) {
            loop = on;
            return this;
        }

        boolean playing() {
            return playing;
        }

        private int frames() {
            return bytes != null ? bytes.length : shorts.length;
        }

        /** Adds {@code n} stereo frames into {@code acc}; false once the sound is over. */
        private boolean mix(int[] acc, int n) {
            float v = volume;
            float p = pan;
            float left = v * Math.min(1, 1 - p);
            float right = v * Math.min(1, 1 + p);
            int frames = frames();
            for (int i = 0; i < n; i++) {
                int at = (int) position;
                if (at >= frames) {
                    if (!loop || frames == 0) {
                        return false;
                    }
                    position -= frames;
                    at = (int) position;
                }
                int s = bytes != null ? bytes[at] * 256 : shorts[at];
                acc[2 * i] += (int) (s * left);
                acc[2 * i + 1] += (int) (s * right);
                position += step;
            }
            return true;
        }
    }

    private final List<Voice> voices = new ArrayList<>();
    private volatile boolean running;
    private Thread thread;

    /** A voice for a signed 8 bit sample played at {@code rate} Hz; it is not playing yet. */
    Voice sample(byte[] signed, double rate) {
        return new Voice(signed, null, rate);
    }

    /** A voice for 16 bit mono at {@code rate} Hz. */
    Voice music(short[] mono, double rate) {
        return new Voice(null, mono, rate);
    }

    /** Plays the voice from its start. */
    synchronized void play(Voice v) {
        if (v == null) {
            return;
        }
        v.position = 0;
        v.playing = true;
        if (!voices.contains(v)) {
            voices.add(v);
        }
    }

    synchronized void stop(Voice v) {
        if (v != null) {
            v.playing = false;
            voices.remove(v);
        }
    }

    synchronized void stopAll() {
        for (Voice v : voices) {
            v.playing = false;
        }
        voices.clear();
    }

    /** Mixes {@code n} stereo frames into {@code out}, 16 bit little endian. */
    synchronized void mix(byte[] out, int n) {
        int[] acc = new int[n * 2];
        for (int i = voices.size() - 1; i >= 0; i--) {
            Voice v = voices.get(i);
            if (!v.mix(acc, n)) {
                v.playing = false;
                voices.remove(i);
            }
        }
        for (int i = 0; i < n * 2; i++) {
            int s = Math.max(-32768, Math.min(32767, acc[i]));
            out[2 * i] = (byte) s;
            out[2 * i + 1] = (byte) (s >> 8);
        }
    }

    /** Opens the output and starts the sound thread; without an output the game is silent. */
    void start(SoundOut out) {
        if (!out.open(RATE, CHUNK * 4 * 6)) {
            return;
        }
        running = true;
        thread = new Thread(() -> {
            byte[] buf = new byte[CHUNK * 4];
            try {
                while (running) {
                    mix(buf, CHUNK);
                    out.write(buf, buf.length);
                }
            } finally {
                out.close();
            }
        }, "citadel-sound");
        thread.setDaemon(true);
        thread.start();
    }

    void close() {
        running = false;
        Thread t = thread;
        if (t != null) {
            try {
                t.join(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
