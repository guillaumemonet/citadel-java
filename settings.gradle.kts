rootProject.name = "citadel"

// The studio's shared library for the ports (ports/amiga-port-kit), built along with the game.
includeBuild("../../amiga-port-kit")

include("core", "tools", "game")
