# Citadel, en Java

*[English version](README.md)*

Le jeu Amiga **Citadel** (*Cytadela*, Virtual Design, 1995) en Java, pour **PC et Android**, qui fonctionne **à
partir des disquettes d'origine du jeu**. Le dépôt ne contient aucune donnée du jeu. C'est un portage de fan, non
officiel et sans but lucratif.

Les règles du jeu ont été traduites du code source 68000 d'origine, publié par ses auteurs sous licence GNU
GPL-3.0, et comparées avec le programme d'origine pas à pas (voir [Fidélité](#fidélité)). Le jeu se joue du hangar
jusqu'à la fin de la campagne, avec ses musiques et ses bruitages ; l'introduction n'est pas encore portée. L'original
dessinait sa 3D par logiciel, case par case ; ici, c'est la carte graphique qui la dessine, dans la fenêtre
d'[amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit) (LWJGL, OpenGL), qui lit aussi le clavier, la
souris, les manettes et le pad tactile.

## Captures d'écran

| | |
|:---:|:---:|
| ![Le titre](docs/screenshots/title.png) | ![Le hangar](docs/screenshots/hangar.png) |
| L'image de couverture sur laquelle finit l'introduction | Le menu du serveur, dans sa police, sur le hangar |
| ![La carte](docs/screenshots/complex-map.png) | ![Un couloir](docs/screenshots/corridor.png) |
| MAPA, le choix du prochain complexe à attaquer | Une colonne de crânes, un visage sculpté et une trousse de soins |
| ![Des ennemis](docs/screenshots/enemies.png) | ![Le laboratoire](docs/screenshots/laboratory.png) |
| Deux ennemis dans le premier complexe | Le laboratoire : chaque complexe a ses propres murs |
| ![Les égouts](docs/screenshots/sewers.png) | ![La prison](docs/screenshots/prison.png) |
| Les égouts | La prison |
| ![Fin de niveau](docs/screenshots/end-level.png) | ![La mort](docs/screenshots/death.png) |
| Le bilan à la fin d'un niveau | La séquence de la mort |
| ![Android](docs/screenshots/android-level.png) | ![Android, le hangar](docs/screenshots/android-hangar.png) |
| Android : le pad tactile Amiga 1200 | Android : le hangar |

*Ces images sont tirées de ce portage en fonctionnement. Le nom, le titre, les graphismes et tous les éléments
d'origine de Citadel restent la propriété de leurs auteurs et ayants droit respectifs.*

## Jouer

Téléchargez la dernière version sur la page [Releases](../../releases/latest) :

- **PC (Windows)** : `citadel-java-<version>-windows.zip`, décompressez-le et lancez
  **`citadel-java\citadel-java.exe`**. Java est inclus, il n'y a rien à installer.
- **Android** (8.0 ou plus récent) : `citadel-java-<version>-android.apk`, ouvrez-le sur le téléphone et autorisez
  l'installation depuis cette source.

## Les données du jeu

Le portage a besoin des cinq disquettes de la **version d'origine** du jeu. Il est développé et testé sur des
images ADF de la version anglaise (Black Legend, 1995) ; le code de protection de l'original y est présent, ce n'est
donc pas une version crackée. Aucune image de préservation (IPF) de Citadel n'a été trouvée dans le catalogue de la
Software Preservation Society. Les versions modifiées ou crackées ne sont pas prises en charge.

| Disquette | Volume | Contenu |
|---|---|---|
| Disquette 1 | disquette AmigaDOS contenant `CITADEL` | le chargeur, SERVER (les menus) et le moteur |
| Disquette 2 (facultative) | bloc d'amorce `CYT2` | l'introduction (pas encore portée) |
| Disquette 3 | bloc d'amorce `CYT3` | introduction, image de couverture, séquence de fin |
| Disquette 4 | bloc d'amorce `CYT4` | panneau, objets, textes, bruitages, la partie neuve |
| Disquette 5 | bloc d'amorce `CYT5` | les niveaux, leurs murs et leurs ennemis, les musiques |

Les disquettes sont reconnues à leur contenu (voir `config_adf.json`), quel que soit leur nom ; les images `.adf`,
`.adz` et `.zip` sont acceptées.

Au premier lancement, le logo d'Eloane Studio s'affiche pendant que le programme les cherche. S'il ne les trouve
pas, il propose de les **importer** depuis l'ordinateur ou le téléphone (**Importer des fichiers…**, ou en les
déposant sur la fenêtre), ou de les copier dans le dossier des données (`~/.amiga-ports/citadel/adf` sur PC, le
dossier propre de l'application sur Android) ; **Ouvrir le dossier**, **Réessayer** et **Quitter** sont proposés
aussi. Le portage ne télécharge jamais le jeu.

Virtual Design a publié le code et les données de Citadel 1.0 sous licence GNU GPL-3.0 sur
[pawelmat/Amiga-Citadel](https://github.com/pawelmat/Amiga-Citadel), et une version Amiga mise à jour (1.3) sur
Aminet.

Rien n'est extrait sur le disque : les disquettes sont lues en mémoire. Niveaux, murs, sprites, palettes, panneau,
polices, textes, musiques et bruitages en viennent tous.

## Construire et lancer

```
./gradlew run                       jouer ; disquettes dans ../adf, ~/.amiga-ports/citadel/adf ou -Padf=<dossier>
./gradlew run --args="LEVEL05B"     aller directement à un niveau, puis suivre la campagne
./gradlew test                      tests (ceux qui lisent les disquettes sont sautés si elles manquent)
./gradlew shot -Plevel=LEVEL03C     une image d'un niveau dans build/shots (-Pscreen=title|hangar|map|endlevel|gameover…)
./gradlew packageApp                la version Windows, avec son propre Java, dans build/distributions
./gradlew -p android assembleRelease   la version Android (SDK Android ; signée si android/keystore.properties existe)
```

Java 21 (JDK) ; le wrapper Gradle est fourni. L'écran de démarrage, la lecture des disquettes, la décompression, la
fenêtre, les rendus, la puce sonore, le lecteur de musiques, les manettes et le pad tactile viennent
d'[amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit), qui est construit avec le jeu et doit se
trouver deux dossiers plus haut, comme dans le dossier de travail du studio :

```bash
git clone https://github.com/guillaumemonet/amiga-port-kit.git ports/amiga-port-kit
git clone https://github.com/guillaumemonet/citadel-java.git ports/citadel-java/citadel-java
cd ports/citadel-java/citadel-java
./gradlew run          # Windows : gradlew.bat run
```

## Manuel

### Les commandes

| Touche | Effet |
|---|---|
| souris | tourner |
| W, S (ou haut, bas) | avancer, reculer |
| A, D | pas de côté |
| gauche, droite | tourner |
| bouton gauche de la souris, Ctrl | tirer |
| E, bouton droit de la souris | utiliser le mur en face : interrupteur, porte, lecteur de carte |
| 1 … 6, 0 | prendre une arme, revenir à la main nue |
| 7, 8, 9 | prendre en main la carte rouge, verte ou bleue ; la tirer sur un lecteur de carte |
| M (ou Tab) | la carte du niveau |
| Z | parasites à l'écran ou non |
| P | pause |
| Échap | quitter le niveau pour le hangar, comme l'original |
| -, + | vitesse du jeu |
| F5, F9 | sauvegarde et chargement rapides (absents de l'original, voir plus bas) |
| F10 | résolution de la 3D : Amiga 320 × 200, basse, haute, ou celle de l'écran |
| F11 ou Alt+Entrée | plein écran |
| F12 | rendu suivant : pixels nets, lissé, lignes de balayage, écran cathodique |

Sur un clavier AZERTY, Z et M restent à leur place : Z est pris par sa position, M par sa lettre. Dans les écrans du
serveur, les flèches (ou W, S, A, D) déplacent, et Entrée, Espace, Échap ou un bouton de la souris choisit. Échap
sur l'image de couverture quitte le jeu. Les sept codes de triche de l'original fonctionnent aussi.

Les manettes fonctionnent dès qu'elles sont branchées (Xbox, PlayStation, 8BitDo…) : croix pour avancer et tourner,
gâchettes hautes pour les pas de côté, A pour tirer, B pour utiliser, X pour l'arme suivante, Y pour la carte, Start
pour quitter le niveau, Select pour la pause.

Sur Android, le jeu se joue en paysage sur un pad tactile habillé en Amiga 1200 autour de l'image : croix à gauche
avec les pas de côté, FIRE et USE à droite, MAP et PAUSE en haut à gauche, ESC et WEAPON en haut à droite. Un
clavier ou une manette fonctionnent aussi.

### Les sauvegardes

Comme dans l'original, le jeu propose de sauvegarder à la fin de chaque niveau, dans un des emplacements de
`Savegame.DAT`, écrit octet pour octet comme celui de l'original ; LOAD GAME, dans le hangar, la recharge. F5 et F9
ajoutent une sauvegarde rapide que l'original n'avait pas : F5 écrit l'emplacement qu'aurait écrit la fin du niveau
précédent, si bien que le recharger fait recommencer le niveau. Les sauvegardes sont rangées dans le dossier des
sauvegardes d'amiga-port-kit : `~/.amiga-ports/citadel/saves` sur PC (ou le dossier donné par la propriété système
`port.saves.dir`), le stockage propre de l'application sur Android. Une sauvegarde laissée par les versions
précédentes est reprise d'elle-même.

### L'affichage

L'écran **Options** du lanceur (cliquer sur « Options » ou appuyer sur O pendant que le logo est affiché) choisit
fenêtre ou plein écran, l'écran et sa résolution, la taille de la fenêtre, le rendu, la mise à l'échelle, la vitesse,
et sur Android la taille, l'opacité et la vibration du pad tactile. Les choix sont gardés dans
`~/.amiga-ports/citadel/display.properties`.

La 3D est dessinée par la carte graphique : les murs de chaque niveau lui sont envoyés une fois, ses textures y
restent, et les sprites sont dessinés groupés par texture. Le jeu tourne à 50 pas par seconde, comme sur un Amiga
PAL, et l'image suit le rafraîchissement de l'écran.

## Organisation du code

| Paquet | Contenu |
|---|---|
| `fr.eloane.citadel.core.disk` | les cinq disquettes : fichiers, blocs chargés par piste, PowerPacker |
| `fr.eloane.citadel.core` | formats des données, modèle des niveaux, règles du jeu, sauvegardes |
| `fr.eloane.citadel.game` | écrans du serveur, affichage 3D, panneau, musiques et bruitages |

`src/main/java` est le jeu lui-même, sans rien de propre à un ordinateur : il est partagé avec la version Android
(`android/`). `src/desktop/java` contient ce qui est propre à un ordinateur : le démarrage et la fenêtre. Les règles
(`core`) ne dépendent ni d'OpenGL ni de la fenêtre, et tournent donc sans affichage dans les tests. Les images de
disquettes, la décompression (PowerPacker), la puce sonore (Paula), le lecteur ProTracker, le mixage et la sortie
du son, sur PC et Android, viennent d'amiga-port-kit.

## Fidélité

Les règles sont comparées avec le programme d'origine pas à pas. Pendant le développement, le moteur d'origine, lu
sur la disquette 1, tourne à côté du portage avec les mêmes touches et les mêmes nombres aléatoires (l'original les
tire de la ROM Kickstart, le portage aussi), et après chaque passe du jeu environ 150 valeurs sont comparées : le
joueur, le cœur et l'horloge, les armes et les munitions, les portes, les ennemis, les objets en vol, la carte
automatique et le plan. Avec les corrections volontaires du portage désactivées (voir plus bas) :

- sur 42 parties jouées avec des commandes au hasard, deux sur chacun des 21 niveaux pendant 400 passes, en marchant,
  en tirant et en changeant d'arme, le portage et l'original restent identiques jusqu'au bout, morts comprises ;
- sur 337 parties commencées sur chaque objet, téléporteur, interrupteur et lecteur de carte des 21 niveaux, avec
  chaque arme en main, 336 restent identiques ; la dernière fait planter le jeu d'origine. Ces parties passent par
  19 téléportations, 101 interrupteurs, 717 explosions et 200 morts ;
- la racine carrée et la rotation de l'original donnent les mêmes résultats que celles du portage sur 500 000
  entrées.

Cette comparaison a trouvé 19 différences dans le portage, toutes corrigées. Les bruitages, l'image, la fin d'un
niveau, les codes de triche et le mode facile ne sont pas comparés ainsi ; ils ont été vérifiés en lisant le code
d'origine. Les 187 tests du dépôt lisent les disquettes et vérifient les formats et les règles ; l'outil de
comparaison lui-même ne fait pas partie du dépôt.

## Écarts connus

- quatre erreurs de l'original sont corrigées, chacune derrière un interrupteur (`GameState.Departures`) qui rend le
  comportement d'origine : la poussée d'un tir ou d'un ennemi va dans sa propre direction (l'original change une
  poussée vers l'ouest ou le sud en une poussée vers l'est ou le nord) ; un déplacement ne peut pas passer dans une
  autre case à travers un mur fermé ; le dernier anneau d'une explosion va là où le dit le code source, et non là où
  l'envoie l'adresse erronée du programme publié ; les objets s'arrêtent au bord de la carte au lieu de revenir de
  l'autre côté ;
- l'introduction n'est pas portée : le jeu commence sur l'image de couverture sur laquelle elle finit ;
- la 3D est dessinée par la carte graphique, en perspective et à la résolution de l'écran, au lieu du rendu
  logiciel case par case de l'original en 320 × 200 ; F10 ramène la résolution de l'Amiga ;
- F5 et F9 (sauvegarde et chargement rapides) n'existent pas dans l'original ;
- les bruitages viennent de l'endroit du niveau où ils se produisent, comme dans l'original, mais ils sont mixés en
  16 bits par amiga-port-kit.

## Origine des sources

Les règles du jeu, les formats et les écrans du serveur ont été traduits du code source 68000 d'origine, publié par
Virtual Design sous licence GNU GPL-3.0 ([pawelmat/Amiga-Citadel](https://github.com/pawelmat/Amiga-Citadel)). Ce
portage est donc une œuvre dérivée de ce code, et il est sous la même licence. Le code 68000 lui-même n'est pas
inclus dans ce dépôt ; le moteur de rendu est nouveau.

## Mentions légales et données du jeu

### Implémentation indépendante du moteur

Ce projet est une réimplémentation indépendante du moteur de *Citadel*, conçue pour reproduire le comportement du
jeu d'origine sur les plateformes modernes.

Le moteur a été traduit du code source d'origine publié par ses auteurs sous licence GNU GPL-3.0 (voir [Origine des
sources](#origine-des-sources)), et comparé avec le programme d'origine. Le dépôt ne contient ni code ni exécutable
du jeu d'origine, ni émulateur.

### Ayants droit

Une recherche des titulaires des droits a été menée en décembre 2026, à partir de sources publiques seulement (ce
n'est pas un avis juridique) :

- *Citadel* a été développé par **Virtual Design**, c'est-à-dire **Paweł Matusz** et **Artur Bardowski**, et édité en
  1995 par **Arrakis Software** (version polonaise) et **Black Legend** (version anglaise).
- En 2022, les auteurs ont publié le code et les données de la version 1.0 sous licence GNU GPL-3.0, et une version
  Amiga mise à jour sur Aminet. En 2026, ils ont sorti *Citadel Remonstered*, un remake pour PC, sur GOG.
- Les droits sont toujours détenus par **Virtual Design**.

Si vous détenez les droits, ou savez qui les détient, ouvrez une *issue* ou contactez l'auteur : nous vous
créditerons volontiers comme vous le souhaitez, ou retirerons le projet à votre demande. D'ici là, toute demande de
retrait sera suivie sans discussion.

### Fichiers du jeu d'origine

Ce projet nécessite des fichiers du jeu d'origine pour fonctionner.

**Les fichiers du jeu d'origine ne sont pas inclus dans ce projet.**

Chaque utilisateur doit se procurer et fournir ses propres fichiers de jeu auprès d'une source légalement
autorisée. Avant de télécharger ou d'utiliser ce moteur, l'utilisateur doit confirmer qu'il possède une copie du jeu
d'origine obtenue légalement.

Le portage est développé et testé uniquement sur des images de la version d'origine non modifiée. Il ne repose sur
aucune version crackée ou modifiée du jeu, et ne les prend pas en charge.

Ni le dépôt, ni le paquet PC, ni l'APK ne contiennent de données du jeu, et le portage ne les télécharge jamais.

Eloane Studio n'héberge, ne distribue ni ne fournit de copies non autorisées de données de jeu protégées par le
droit d'auteur.

### Captures d'écran

Les captures d'écran de ce README sont tirées de ce portage en fonctionnement, seulement pour illustrer le projet.
Le nom, le titre, les graphismes et tous les éléments d'origine du jeu qui y figurent restent la propriété de leurs
auteurs et ayants droit respectifs.

### Droits d'auteur et marques

Les noms, marques, graphismes, musiques, niveaux et autres éléments propriétaires de *Citadel* restent la propriété
de leurs titulaires respectifs (Virtual Design).

Ce projet est une implémentation indépendante et non officielle ; il n'est ni affilié, ni approuvé, ni soutenu par
les développeurs ou les éditeurs du jeu d'origine.

Ce projet est strictement non commercial. Si un ayant droit souhaite son retrait, il suffit d'ouvrir une *issue* ou
de contacter l'auteur.

### Licence

Le code de ce dépôt est sous licence [GNU GPL-3.0](LICENSE), celle des sources d'origine dont il est traduit.
amiga-port-kit, qu'il utilise, est sous licence MIT, qui est compatible. La licence ne couvre ni les données du jeu,
que ce dépôt ne contient pas, ni le nom et le logo d'Eloane Studio : voir
[branding/LICENSE.md](https://github.com/guillaumemonet/amiga-port-kit/blob/main/branding/LICENSE.md) dans
amiga-port-kit. Il est fourni sans aucune garantie.

### Préservation

Ce projet a pour but de préserver le comportement technique et l'expérience de jeu des jeux vidéo classiques, tout
en les rendant accessibles sur les systèmes modernes.

Le moteur est fourni à des fins de compatibilité, de préservation et d'éducation.

## Crédits

Jeu d'origine : **Virtual Design** (Paweł Matusz, Artur Bardowski), Copyright © 1995, 2022 Virtual Design ; code
d'origine de Kane of Suspect ; édité par **Arrakis Software** et **Black Legend** (1995). Sources d'origine :
[pawelmat/Amiga-Citadel](https://github.com/pawelmat/Amiga-Citadel). Version Java :
**[Guillaume Monet](https://github.com/guillaumemonet)**, [Eloane Studio](https://studio.eloane.fr/). Écran de
démarrage, lecture des disquettes, affichage et son : [amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit).
