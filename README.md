# Texture Lab

Pick single textures from different resource packs without leaving the game. Sword from one pack, crystals from another, sky from a third. Fabric, Minecraft 1.21.11.

Right Shift opens the menu. You can change the key in Controls.

Website: https://vzc1.github.io/texture-lab/

## Download
**[Download Texture Lab 1.12.0 (beta)](https://github.com/vzc1/texture-lab/raw/main/download/texturelab-mc1.21.11-1.12.0.jar)**

It's a beta: it hasn't been tried with Sodium, Iris or many real packs yet.


**New to it?** Open **Add packs** and look at **Picks**: 20 PvP packs that are good for mixing, added with one click from their makers on Modrinth.

## Installing
1. Install Fabric Loader for Minecraft 1.21.11.
2. Put `texturelab-mc1.21.11-1.12.0.jar` and Fabric API in your `mods` folder.
3. If you have an older Pack Lab or StyleVault jar in there, delete it.

## Using it
The mod comes with no textures of its own. It reads the packs in your `resourcepacks` folder and splits them up.

The common PvP stuff has its own page. Anything else a pack changes (planks, ores, food, mobs, particles...) is under "More textures": click the texture, then click the pack you want it from.

## Adding packs
Click Add packs in the menu.
- **Modrinth:** search all their packs and click Add. The mod only contacts Modrinth when you open this window, and only downloads packs you pick.
- **My downloads:** shows the packs in your Downloads folder, so you can add them with one click. You can also pick files yourself.
- **Other sites:** opens the PvP pack sites PacksMC and PVPRP in your browser. Packs you download there show up under My downloads.

You can also drop a .zip or a pack folder onto the menu.

Capes, hats and auras are only visible to you. The official Minecraft capes are loaded from Mojang's skin server the first time you open the page, so that needs internet once. For your own capes, put 64x32 PNGs in `config/stylevault/capes`.

The mod used to be called StyleVault, then Pack Lab. Its ID and config folder still use that name, so old settings keep working.

## Building
`gradle build`, the jar ends up in `build/libs`. `gradle runClientGameTest` starts the game and runs through the menu.

## How AI was used
The code, icon, menu art, sounds and redrawn capes were made with Claude, an AI assistant. The idea, the design choices and the feedback came from a person.

## License
MIT, see `LICENSE`. The Inter font has its own license, in `src/main/resources/assets/stylevault/font/inter_license.txt`. Not affiliated with Mojang, Microsoft, Modrinth, PacksMC or PVPRP.
