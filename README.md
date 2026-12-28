# Citadel, in Java

*[Version française](README_fr.md)*

The Amiga game **Citadel** (*Cytadela*, Virtual Design, 1995) in Java, for **PC and Android**, running **from the
original game disks**. The repository contains no game data. This is an unofficial, non-profit fan port.

The rules of the game were translated from the original 68000 source code, published by its authors under the GNU
GPL-3.0, and compared with the original program step by step (see [Faithfulness](#faithfulness)). The game can be
played from the hangar to the end of the campaign, with its music and sounds; the introduction is not ported yet.
The original drew its 3D in software, cell by cell; here the graphics card draws it, through the
[amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit) window (LWJGL, OpenGL), which also reads the
keyboard, the mouse, gamepads and the touch pad.

## Screenshots

| | |
|:---:|:---:|
| ![The title](docs/screenshots/title.png) | ![The hangar](docs/screenshots/hangar.png) |
| The cover picture the introduction ends on | The server's menu, in its own font, over the hangar |
| ![The map](docs/screenshots/complex-map.png) | ![A corridor](docs/screenshots/corridor.png) |
| MAPA, choosing the next complex to attack | A column of skulls, a carved face and a first aid kit |
| ![Enemies](docs/screenshots/enemies.png) | ![The laboratory](docs/screenshots/laboratory.png) |
| Two enemies in the first complex | The laboratory: each complex has its own walls |
| ![The sewers](docs/screenshots/sewers.png) | ![The prison](docs/screenshots/prison.png) |
| The sewers | The prison |
| ![End of a level](docs/screenshots/end-level.png) | ![Death](docs/screenshots/death.png) |
| The report at the end of a level | The death sequence |
| ![Android](docs/screenshots/android-level.png) | ![Android, the hangar](docs/screenshots/android-hangar.png) |
| Android: the Amiga 1200 touch pad | Android: the hangar |

*These pictures are taken from this port running. The Citadel name, title, graphics and all original assets remain
the property of their respective authors and rights holders.*

## Playing

Download the latest version from the [Releases](../../releases/latest) page:

- **PC (Windows)**: `citadel-java-<version>-windows.zip`, unzip it and run **`citadel-java\citadel-java.exe`**.
  Java is included, there is nothing to install.
- **Android** (8.0 or newer): `citadel-java-<version>-android.apk`, open it on the phone and allow installation
  from that source.

## The game data

The port needs the five disks of the **original release** of the game. It is developed and tested on ADF images
of the English release (Black Legend, 1995); the protection code of the original is present on them, so they are
not a cracked version. No preservation image (IPF) of Citadel was found in the Software Preservation Society
catalogue. Modified or cracked versions are not supported.

| Disk | Volume | Contents |
|---|---|---|
| Disk 1 | AmigaDOS disk holding `CITADEL` | the loader, SERVER (menus) and the engine |
| Disk 2 (optional) | boot block `CYT2` | the introduction (not ported yet) |
| Disk 3 | boot block `CYT3` | introduction, cover picture, end sequence |
| Disk 4 | boot block `CYT4` | panel, objects, texts, sounds, the new game |
| Disk 5 | boot block `CYT5` | the levels, their walls and enemies, the music |

The disks are recognised by their content (see `config_adf.json`), whatever their names; `.adf`, `.adz` and `.zip`
images are accepted.

On first launch, the Eloane Studio logo is shown while the program looks for them. If they are missing, it offers
to **import** them from your computer or phone (**Import files…**, or drop them on the window), or you can copy
them into the data folder (`~/.amiga-ports/citadel/adf` on PC, the application's own folder on Android); **Open
folder**, **Retry** and **Quit** are offered too. The port never downloads the game.

Virtual Design published the code and data of Citadel 1.0 under the GNU GPL-3.0 at
[pawelmat/Amiga-Citadel](https://github.com/pawelmat/Amiga-Citadel), and an updated Amiga version (1.3) on Aminet.

Nothing is extracted to disk: the disks are read in memory. Levels, walls, sprites, palettes, the panel, fonts,
texts, music and sounds all come from them.

## Build and run

```
./gradlew run                       play; disks in ../adf, ~/.amiga-ports/citadel/adf or -Padf=<folder>
./gradlew run --args="LEVEL05B"     go straight into a level, and on through the campaign
./gradlew test                      tests (those that read the disks are skipped when the disks are missing)
./gradlew shot -Plevel=LEVEL03C     one picture of a level in build/shots (-Pscreen=title|hangar|map|endlevel|gameover…)
./gradlew packageApp                the Windows version, with its own Java, in build/distributions
./gradlew -p android assembleRelease   the Android version (Android SDK; signed when android/keystore.properties exists)
```

Java 21 (JDK); the Gradle wrapper is provided. The start-up screen, disk reading, unpacking, window, renderings,
sound chip, music player, gamepads and touch pad come from
[amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit), which is built with the game and must sit two
folders up, as in the studio's working folder:

```bash
git clone https://github.com/guillaumemonet/amiga-port-kit.git ports/amiga-port-kit
git clone https://github.com/guillaumemonet/citadel-java.git ports/citadel-java/citadel-java
cd ports/citadel-java/citadel-java
./gradlew run          # Windows: gradlew.bat run
```

## Manual

### Controls

| Key | Effect |
|---|---|
| mouse | turn |
| W, S (or up, down) | walk forward, back |
| A, D | step aside |
| left, right | turn |
| left mouse button, Ctrl | fire |
| E, right mouse button | use the wall in front: switch, door, card reader |
| 1 … 6, 0 | take a weapon, back to the bare hand |
| 7, 8, 9 | take the red, green or blue card in hand; fire it at a card reader |
| M (or Tab) | the map of the level |
| Z | interference on or off |
| P | pause |
| Escape | leave the level for the hangar, as in the original |
| -, + | pace of the game |
| F5, F9 | quick save and load (not in the original, see below) |
| F10 | resolution of the 3D: Amiga 320 × 200, low, high, or the screen's own |
| F11 or Alt+Enter | full screen |
| F12 | next rendering: sharp pixels, smooth, scanlines, CRT screen |

On an AZERTY keyboard, Z and M stay where they belong: Z goes by its position, M by its letter. In the server's
screens, the arrows (or W, S, A, D) move, and Enter, Space, Escape or a mouse button chooses.
Escape on the cover picture quits. The seven cheat codes of the original work too.

Gamepads work as they are plugged in (Xbox, PlayStation, 8BitDo…): D-pad to walk and turn, shoulders to step
aside, A to fire, B to use, X for the next weapon, Y for the map, Start to leave the level, Select to pause.

On Android the game is played in landscape on a touch pad dressed as an Amiga 1200 around the picture: D-pad on
the left with the steps aside, FIRE and USE on the right, MAP and PAUSE at the top left, ESC and WEAPON at the top
right. A keyboard or a gamepad works too.

### Saved games

As in the original, the game offers to save at the end of each level, in one of the slots of `Savegame.DAT`,
written byte for byte like the original's; LOAD GAME in the hangar loads it. F5 and F9 add a quick save the
original does not have: F5 writes the slot the end of the previous level would have written, so loading it starts
the level over. The saves are kept in the saves folder of amiga-port-kit: `~/.amiga-ports/citadel/saves` on PC (or
the folder given by the `port.saves.dir` system property), the application's own storage on Android. A save left
by earlier versions is taken over by itself.

### Display

The **Options** screen of the launcher (click "Options" or press O while the logo is shown) chooses window or full
screen, the screen and its resolution, the window size, the rendering, the scaling, the pace, and on Android the
touch pad's size, opacity and vibration. The choices are kept in `~/.amiga-ports/citadel/display.properties`.

The 3D is drawn by the graphics card: each level's walls are sent to it once, its textures stay on it, and the
sprites are drawn grouped by texture. The game runs at 50 steps a second, as on a PAL Amiga, and the picture
follows the screen's refresh.

## How the code is organised

| Package | Contents |
|---|---|
| `fr.eloane.citadel.core.disk` | the five disks: files, track-loaded blocks, PowerPacker |
| `fr.eloane.citadel.core` | data formats, level model, rules of the game, saved games |
| `fr.eloane.citadel.game` | the server's screens, 3D display, panel, music and sounds |

`src/main/java` is the game itself, with nothing that belongs to a computer: it is shared with the Android version
(`android/`). `src/desktop/java` holds what is proper to a computer: the start-up and the window. The rules
(`core`) depend neither on OpenGL nor on the window, so they run headless in the tests. The disk images, the
unpacking (PowerPacker), the sound chip (Paula), the ProTracker player, the mixing and the sound output, on PC and
Android, come from amiga-port-kit.

## Faithfulness

The rules are compared with the original program step by step. During development, the original engine, read from
disk 1, is run beside the port with the same keys and the same random numbers (the original draws them from the
Kickstart ROM, and so does the port), and after each pass of the game about 150 values are compared: the player,
the heart and the clock, weapons and ammunition, doors, enemies, objects in flight, the automap and the map. With
the port's deliberate changes switched off (see below):

- in 42 games played with random controls, two on each of the 21 levels for 400 passes, walking, shooting and
  changing weapon, the port and the original stay identical to the end, deaths included;
- of 337 games started on every item, teleporter, switch and card reader of the 21 levels, with every weapon in
  hand, 336 stay identical; the last one crashes the original game. These games go through 19 teleports, 101
  switches, 717 explosions and 200 deaths;
- the square root and the rotation of the original give the same results as the port's over 500,000 inputs.

This comparison found 19 differences in the port, all corrected. The sounds, the picture, the end of a level, the
cheat codes and the easy mode are not compared this way; they were checked by reading the original code. The 187
tests of the repository read the disks and check the formats and the rules; the comparison tool itself is not part
of the repository.

## Known differences

- four mistakes of the original are corrected, each of them behind a switch (`GameState.Departures`) that brings
  the original's behaviour back: the push of a shot or an enemy goes in its own direction (the original turns a
  push west or south into one east or north); a move cannot cross into another square through a shut wall; the
  last ring of an explosion goes where the source code says, instead of where the released program's wrong address
  sends it; objects stop at the edge of the map instead of coming back on the other side;
- the introduction is not ported: the game starts on the cover picture the introduction ends on;
- the 3D is drawn by the graphics card, in perspective and at the screen's resolution, instead of the original's
  cell-by-cell software renderer at 320 × 200; F10 brings back the Amiga's resolution;
- F5 and F9 (quick save and load) are not in the original;
- the sounds come from where they are made in the level, as in the original, but they are mixed in 16 bits by
  amiga-port-kit.

## Origin of the sources

The rules of the game, the formats and the server's screens were translated from the original 68000 source code,
published by Virtual Design under the GNU GPL-3.0 ([pawelmat/Amiga-Citadel](https://github.com/pawelmat/Amiga-Citadel)).
This port is therefore a derivative work of that code, and is under the same licence. The 68000 code itself is not
included in this repository; the renderer is new.

## Legal Notice & Game Assets

### Independent Engine Implementation

This project is an independent reimplementation of the *Citadel* engine, designed to reproduce the original
game's behaviour on modern platforms.

The engine was translated from the original source code published by its authors under the GNU GPL-3.0 (see
[Origin of the sources](#origin-of-the-sources)), and compared with the original program. The repository contains
none of the original game's code or executables, and no emulator.

### Rights holders

The holders of the rights were researched in December 2026, from public sources only (this is not legal advice):

- *Citadel* was developed by **Virtual Design**, that is **Paweł Matusz** and **Artur Bardowski**, and published in
  1995 by **Arrakis Software** (Polish version) and **Black Legend** (English version).
- In 2022 the authors published the code and data of version 1.0 under the GNU GPL-3.0, and an updated Amiga
  version on Aminet. In 2026 they released *Citadel Remonstered*, a remake for PC, on GOG.
- The rights are still held by **Virtual Design**.

If you hold the rights, or know who does, please open an issue or contact the author: we will gladly credit you as
you wish, or take the project down at your request. Until then, any request for removal will be honoured without
argument.

### Original Game Files

This project requires original game files to run.

**Original game files are not included in this project.**

Users must obtain and provide their own game files from a legally authorized source. Before downloading or using
this engine, users are required to confirm that they possess a legally obtained copy of the original game.

The port is developed and tested only on images of the original, unmodified release. It does not rely on, and
does not support, cracked or otherwise modified versions of the game.

Neither the repository, the PC package nor the APK contains the game data, and the port never downloads it.

Eloane Studio does not host, distribute, or provide unauthorized copies of copyrighted game assets.

### Screenshots

The screenshots in this README are taken from this port running, only to illustrate the project. The game's name,
title, graphics and all original assets shown remain the property of their respective authors and rights holders.

### Copyright & Trademarks

All original game names, trademarks, graphics, music, levels and other proprietary assets of *Citadel* remain the
property of their respective copyright holders (Virtual Design).

This project is an independent, unofficial implementation and is not affiliated with, endorsed by, or sponsored
by the original game's developers or publishers.

This project is strictly non-commercial; if a rights holder wishes it to be taken down, just open an issue or
contact the author.

### License

The code of this repository is under the [GNU GPL-3.0](LICENSE), the licence of the original sources it is
translated from. amiga-port-kit, which it uses, is under the MIT licence, which is compatible. The licence covers
neither the game data, which this repository does not contain, nor the Eloane Studio name and logo: see
[branding/LICENSE.md](https://github.com/guillaumemonet/amiga-port-kit/blob/main/branding/LICENSE.md) in
amiga-port-kit. It comes with absolutely no warranty of any kind.

### Preservation

The purpose of this project is to preserve the technical behavior and gameplay experience of classic video games
while making them accessible on modern systems.

The engine is provided for compatibility, preservation, and educational purposes.

## Credits

Original game: **Virtual Design** (Paweł Matusz, Artur Bardowski), Copyright © 1995, 2022 Virtual Design; original
code by Kane of Suspect; published by **Arrakis Software** and **Black Legend** (1995). Original sources:
[pawelmat/Amiga-Citadel](https://github.com/pawelmat/Amiga-Citadel). Java version:
**[Guillaume Monet](https://github.com/guillaumemonet)**, [Eloane Studio](https://studio.eloane.fr/en/). Start-up
screen, disk reading, display and sound: [amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit).
