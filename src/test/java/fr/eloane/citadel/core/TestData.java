package fr.eloane.citadel.core;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Assumptions;

import fr.eloane.citadel.core.disk.GameDisks;

/**
 * The game's five original disks, which every test that needs real data reads, in memory. They are
 * not part of this repository: Gradle passes the {@code citadel.adf} folder (../adf by default),
 * and the tests that need them are skipped, never passed, when they are missing.
 */
final class TestData {

    private static GameDisks disks;
    private static boolean looked;

    private TestData() {
    }

    /** The disks, or the test is skipped. */
    static synchronized GameDisks disks() {
        if (!looked) {
            looked = true;
            Path dir = Path.of(System.getProperty("citadel.adf", "../adf"));
            if (GameDisks.present(dir)) {
                try {
                    disks = GameDisks.open(dir);
                } catch (IOException e) {
                    disks = null;
                }
            }
        }
        Assumptions.assumeTrue(disks != null, "the Citadel disks are not present");
        return disks;
    }

    /** The disks as a data source, for the loaders' {@code loadFrom(DataSource)}. */
    static DataSource data() {
        return disks();
    }

    /** A file, under its path in the authors' Data/ folder (GAME/Store/ST.DAT...). */
    static byte[] read(String path) throws IOException {
        GameDisks d = disks();
        Assumptions.assumeTrue(d.has(path), path + " is not on the disks");
        return d.read(path);
    }

    /** A map by name, such as LEVEL01A.MAP. */
    static Level level(String name) throws IOException {
        GameDisks d = disks();
        Assumptions.assumeTrue(d.has(Level.MAPS + name), name + " is not on the disks");
        return Level.load(d, name);
    }

    /** Every map on the disks, as names such as LEVEL01A.MAP, sorted. */
    static List<String> mapNames() {
        List<String> out = new ArrayList<String>();
        for (String p : disks().paths()) {
            if (p.startsWith(Level.MAPS)) {
                out.add(p.substring(Level.MAPS.length()));
            }
        }
        out.sort(null);
        return out;
    }
}
