package fr.eloane.citadel.game;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import fr.eloane.citadel.core.disk.GameDisks;
import fr.eloane.kit.adf.Adf;
import fr.eloane.kit.data.DataDirs;
import fr.eloane.kit.data.DiskSet;
import fr.eloane.kit.data.PortConfig;
import fr.eloane.kit.data.Saves;
import fr.eloane.kit.launcher.PortLauncher;

/**
 * The five original floppies, found before the game starts, and the folder the game saves in.
 *
 * The port ships no game data: it reads the Citadel disks and decodes everything it needs from
 * them, in memory, as it goes. The studio's start-up screen, from amiga-port-kit, looks for them
 * ({@code citadel.adf} first, then {@code ~/.amiga-ports/citadel/adf}, {@code adf},
 * {@code ../adf}), and when they are missing offers to import the player's own. What it expects is
 * described by {@code config_adf.json}.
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
            images.add(d.adf());
        }
        return GameDisks.of(images, "the disks found by the launcher");
    }

    /**
     * The kit's saves folder, {@code ~/.amiga-ports/citadel/saves} ({@code -Dport.saves.dir} for
     * another). A save file left by the versions before it, in the per-user folder they used, is
     * taken over the first time.
     */
    static Saves saves() {
        Saves saves;
        try {
            saves = Saves.desktop(PortConfig.locate(Disks.class.getClassLoader()));
        } catch (IOException e) {
            saves = Saves.desktop("citadel");
        }
        try {
            Path older = olderFolder().resolve(Server.SAVE_FILE);
            if (!saves.exists(Server.SAVE_FILE) && Files.isRegularFile(older)) {
                saves.writeBytes(Server.SAVE_FILE, Files.readAllBytes(older));
                System.out.println("save file taken over from " + older);
            }
        } catch (IOException | RuntimeException e) {
            System.out.println("cannot take over the old save file: " + e.getMessage());
        }
        return saves;
    }

    /** Where the versions before the kit's saves folder kept the save file. */
    private static Path olderFolder() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String user = System.getProperty("user.home");
        if (os.contains("win")) {
            String local = System.getenv("LOCALAPPDATA");
            return Path.of(local != null ? local : user, "Citadel");
        }
        if (os.contains("mac")) {
            return Path.of(user, "Library/Application Support/Citadel");
        }
        String xdg = System.getenv("XDG_DATA_HOME");
        return Path.of(xdg != null && !xdg.isEmpty() ? xdg : user + "/.local/share", "citadel");
    }
}
