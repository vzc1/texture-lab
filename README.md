# StyleVault

In-game texture mixer for Minecraft 1.21.11 (Fabric). Press **Right Shift** and pick a crystal, sword, armor, sky, fire and so on, one at a time.

## Install
1. Install Fabric Loader for 1.21.11 and put Fabric API in `mods`.
2. Put `stylevault-mc1.21.11-1.1.2.jar` in `mods`.

## Textures
The menu only shows styles from your own packs. Every pack in `resourcepacks` is split into styles automatically:
- drag `.zip` packs onto the StyleVault screen, or
- put them in `resourcepacks`.

The PACKSMC button opens packsmc.com to download packs. The mod does not download or include packs itself: PacksMC's terms forbid automated downloads and bundling creators' files.

Your own capes: 64x32 (or larger, same ratio) PNG files in `config/stylevault/capes`.

## Build
`gradle build` makes the jar in `build/libs`. `gradle runClientGameTest` runs the in-game test.
