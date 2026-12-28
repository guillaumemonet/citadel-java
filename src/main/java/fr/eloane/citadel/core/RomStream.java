package fr.eloane.citadel.core;

import java.util.Random;

/**
 * Where the engine's random numbers come from.
 *
 * <p>The original has no generator. {@code GetRandom} and the few places that do the same thing
 * inline read Kickstart ROM through a pointer, {@code sv_RomAddr}, that walks a 64 KB window and
 * wraps with {@code andi.l #$ffff} / {@code or.l #$f90000}: a word at a time for GetRandom, two
 * words for an enemy's turn, a byte and its neighbour 30 or 40 further for a drunk step, and 81
 * pairs of words, without the wrap, for the interference burst. {@link GameState} keeps that
 * pointer as an offset into this stream and reads it the same way, so a stream that holds the
 * same bytes gives the same game.
 *
 * <p>The port has no ROM to read and does not need one: {@link #seeded} fills the window with a
 * fixed pseudo-random sequence. Development tools that run the original program next to the port
 * hand both the same bytes.
 */
@FunctionalInterface
public interface RomStream {

    /** The window GetRandom wraps in, 64 KB. */
    int WINDOW = 0x10000;
    /** How far past the window a read may land: the burst's 324 bytes and a drunk step's +42. */
    int OVERHANG = 0x400;

    /**
     * @param offset 0 to {@code WINDOW + OVERHANG - 1}
     * @return the byte at that offset of the window, 0..255
     */
    int byteAt(int offset);

    /** A window of pseudo-random bytes, the same for the same seed. */
    static RomStream seeded(long seed) {
        byte[] b = new byte[WINDOW + OVERHANG];
        new Random(seed).nextBytes(b);
        return of(b);
    }

    /** A window of given bytes; reads past their end give 0. */
    static RomStream of(byte[] bytes) {
        byte[] b = bytes.clone();
        return i -> i >= 0 && i < b.length ? b[i] & 0xff : 0;
    }
}
