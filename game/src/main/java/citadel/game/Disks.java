package citadel.game;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import citadel.core.disk.Adf;
import citadel.core.disk.GameDisks;
import fr.eloane.kit.data.DataDirs;
import fr.eloane.kit.data.DiskSet;
import fr.eloane.kit.data.PortConfig;
import fr.eloane.kit.launcher.PortLauncher;

/**
 * The five original floppies, found before the game starts.
 *
 * The port ships no game data: it reads the Citadel disks, as {@code .adf} images, and decodes
 * everything it needs from them as it goes. The studio's start-up screen, from amiga-port-kit,
 * looks for them ({@code citadel.adf} first, then {@code ~/.amiga-ports/citadel/adf},
 * {@code adf}, {@code ../adf}), and when they are missing offers to download them or to import
 * the player's own. What it expects is described by {@code config_adf.json}.
 */
final class Disks {

    private Disks() {
    }

    /**
     * Shows the start-up screen and opens the disks it found.
     *
     * @return the disks, or null when the player quit without them
     */
    static GameDisks launch() throws IOException {
        PortConfig config = PortConfig.locate(Disks.class.getClassLoader());
        DataDirs base = DataDirs.desktop(config);
        List<Path> search = new ArrayList<Path>();
        String forced = System.getProperty("citadel.adf");
        if (forced != null) {
            search.add(Path.of(forced).toAbsolutePath().normalize());
        }
        search.addAll(base.search());
        DiskSet set = PortLauncher.launch(config, PortLauncher.Options.defaults()
                .withDirs(new DataDirs(base.storage(), search)).withExitOnQuit(false));
        if (set == null || set.isEmpty()) {
            return null;
        }
        List<Adf> images = new ArrayList<Adf>();
        for (DiskSet.Disk d : set.disks()) {
            fr.eloane.kit.adf.Adf adf = d.adf();
            images.add(new Adf(adf.name(), adf.sectors(0, adf.blockCount())));
        }
        return GameDisks.of(images, "the disks found by the launcher");
    }

    /** Where a packaged game keeps its saves. */
    static File userHome() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String user = System.getProperty("user.home");
        if (os.contains("win")) {
            String local = System.getenv("LOCALAPPDATA");
            return new File(local != null ? local : user, "Citadel");
        }
        if (os.contains("mac")) {
            return new File(user, "Library/Application Support/Citadel");
        }
        String xdg = System.getenv("XDG_DATA_HOME");
        return new File(xdg != null && !xdg.isEmpty() ? xdg : user + "/.local/share", "citadel");
    }
}
