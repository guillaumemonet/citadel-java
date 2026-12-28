package fr.eloane.citadel.core;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import fr.eloane.kit.audio.Module;
import fr.eloane.kit.audio.Paula;
import fr.eloane.kit.audio.ProTracker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The ".pro" modules, and the kit's ProTracker replayer that plays them. */
class MusicTest {

    private static byte[] module(String path) throws Exception {
        return TestData.read(path);
    }

    @Test
    @DisplayName("mt_init's layout accounts for every byte of the server's main music")
    void theLayoutAddsUp() throws Exception {
        ProModule m = ProModule.read(module("INTRO/MODS/mod.aconcagua.pro"));
        assertEquals(43, m.length());
        assertEquals(73, m.trackCount(), "the largest entry of the position tables, plus one");
        int samples = 0;
        for (int i = 0; i < ProModule.SAMPLES; i++) {
            samples += m.sample(i).lengthWords() * 2;
        }
        // 762 + tracks + the note table's size word and table + the samples = the file
        assertEquals(149174, samples);
        int[] cell = m.cell(0, 0, 0);
        assertTrue(cell[0] == 0 || (cell[0] >= 113 && cell[0] <= 907), "a period: " + cell[0]);
    }

    private static final String[] SONGS = {"INTRO/MODS/mod.aconcagua.pro",
        "INTRO/MODS/mod.dirranbandi.pro", "INTRO/MODS/mod.brief1.pro",
        "INTRO/MODS/mod.MiedzyEtapy.pro", "INTRO/STORE/mod.death.pro"};

    @Test
    @DisplayName("the ProTracker module made of each song holds the same notes, samples and song")
    void theModHoldsTheSameSong() throws Exception {
        for (String p : SONGS) {
            ProModule m = ProModule.read(module(p));
            Module mod = Module.read(m.toMod());
            assertEquals(m.length(), mod.songLength, p);
            for (int i = 0; i < ProModule.SAMPLES; i++) {
                ProModule.Sample s = m.sample(i);
                Module.Sample k = mod.samples[i + 1];
                String what = p + " sample " + (i + 1);
                assertEquals(s.lengthWords(), k.length, what);
                assertEquals(s.fineTune(), k.finetune, what);
                assertEquals(s.volume(), k.volume, what);
                assertEquals(s.repeatWords(), k.repeatStart, what);
                assertEquals(Math.max(1, s.replenWords()), k.repeatLength, what);
                byte[] data = m.sampleData(i);
                byte[] all = mod.sampleData();
                for (int b = 0; b < data.length; b++) {
                    assertEquals(data[b], all[k.offset + b], what + " byte " + b);
                }
            }
            for (int pos = 0; pos < m.length(); pos++) {
                for (int row = 0; row < ProModule.ROWS; row++) {
                    for (int c = 0; c < ProModule.CHANNELS; c++) {
                        int cell = mod.cell(mod.order[pos], row, c);
                        int[] note = m.cell(pos, row, c);
                        String what = p + " " + pos + "/" + row + "/" + c;
                        assertEquals(note[0], (cell >>> 16) & 0x0fff, what);
                        assertEquals(note[1], ((cell >>> 24) & 0xf0) | ((cell >>> 12) & 0x0f), what);
                        assertEquals(note[2], cell & 0x0fff, what);
                    }
                }
            }
        }
    }

    @Test
    @DisplayName("each song plays on the kit's replayer, once a VBLANK, and is not silent")
    void itPlays() throws Exception {
        for (String p : SONGS) {
            Paula paula = new Paula(11025);
            ProTracker music = new ProTracker(Module.read(ProModule.read(module(p)).toMod()), paula);
            music.vblank(true);
            music.start();
            float[] out = new float[11025 * 2];
            double energy = 0;
            for (int second = 0; second < 20; second++) {
                paula.mix(out, 11025);
                for (float f : out) {
                    energy += Math.abs(f);
                }
            }
            assertTrue(music.playing(), p + " stopped");
            assertTrue(energy > 20 * 11025 * 2 * 0.005, p + " is close to silent: " + energy);
        }
    }

    @Test
    @DisplayName("anything too short to hold the tables is refused")
    void rejectsGarbage() {
        assertThrows(java.io.IOException.class, () -> ProModule.read(new byte[100]));
    }
}
