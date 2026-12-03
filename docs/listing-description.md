# Build Blueprint

**See any build as see-through ghost blocks in your world, then build it block by block.**

Build Blueprint is a client-side mod for **Fabric, Forge and NeoForge**. It only runs on your computer, so it works in singleplayer **and on any server**, with nothing to install on the server.

## Copy builds from any server or world
Found a build you love on a server, a friend's world or your own old save? **Copy it**:
1. Press **Insert** while looking at one corner of the build. A box starts on that block.
2. Make the box as big as the build with the **arrow keys** (Shift = 5 blocks, Alt = shrink, Ctrl + Up/Down = top/bottom), or look at the far corner and press **Page Down** to stretch it there.
3. Press **Insert** again, give it a name, and choose whether to leave out the ground and trees.

The build is saved to your **Saved builds**, ready to place as a blueprint in any other world or server. It works anywhere you can see the blocks: no operator rights or server plugins needed.

## Features
- **Ghost preview**: every block still to place is shown as a see-through copy of the real block. Blocks in the way get a red outline.
- **Materials list**: what the build needs, what you already have, and what's still missing (whole build or the current layer).
- **Layer by layer**: build from the bottom up, one layer at a time (Home / End).
- **Move, turn and place**: arrow keys move it, Page Down turns it, Delete places (locks) it so it can't slide away.
- **Block swapping**: change a whole wood, stone or colour set at once (turn an oak boat into spruce in one click), or swap single blocks.
- **Mirror** a build, or **drop it to the ground** in one click.
- **Auto-build in Creative**: places the whole build or one layer for you (operators only on servers), with undo.
- **Next block helper**: highlights the next block to place and tells you where it is.
- **Pick from ghost**: middle-click a ghost block to grab that block from your inventory.
- **Chest finder**: chests you've opened that hold blocks you still need are outlined in green.
- **Style**: pick the colors of the ghost blocks and the boxes the mod draws, and the sounds for a finished layer and build (Settings → Style).
- **Counts shulker boxes and your ender chest**, and **auto-swap** puts the next needed block in your hand when a stack runs out.
- **Arrow back to your build** when you wander off, and a **time left** guess at your building speed.
- **Spots for held block**: hold a block and every spot near you that still needs it lights up.
- **Remembers your blueprint** in every world and server, so it's still there when you come back.
- **Progress stats**: time spent and blocks per minute.
- **Schematic files**: .schem (WorldEdit / Sponge), .litematic (Litematica) and .nbt (structure blocks) show up in Saved builds, and `/buildblueprint export` saves any build as a .schem.

## Keys (all rebindable in Controls → Build Blueprint)
| Key | Does |
|---|---|
| B | Menu: materials, layers, swaps, saved builds, settings (Page Up if you installed before 1.4.10) |
| Arrow keys | Move the blueprint (Shift = 5 blocks, Ctrl = up/down) |
| Page Down | Turn 90° |
| Delete | Place / unlock |
| Home / End | Layer up / down |
| Insert | Copy a build |

## Free Block Blueprint app (Windows and phone)
Design builds block by block in 3D with real Minecraft textures, start from **1,400+ community templates** (shared under open licenses, each credited to its creator) or Minecraft's own buildings, then press **Send to Minecraft**. Builds you copy in-game show up in the app too. Download it from the GitHub page linked below.

## Versions
- **Fabric** 1.16.2 – 26.3 (Fabric API required)
- **Forge** 1.16.5 – 26.3
- **NeoForge** 1.20.2 – 26.3

Every file is tested before it's uploaded: the real game is started with it, joins a world and uses the mod. Files marked Beta haven't passed that test on every version yet. Found a bug? Please report it on GitHub.

## Links
- App download, source and bug reports: https://github.com/CosmicLogic0/block-blueprint

*Please respect other players' work: ask before copying someone's build, and give credit when you share it.*


## 🤝 Invite friends in game (server part)

Put Build Blueprint on the server too and players can invite each other in game - no codes to send. Open the menu > **Build with friends** > **Invite & join on this server**: invite anyone on the server who has the mod, and they join your placed build in one click. Builds other players share show up there too.

- **Paper / Spigot / Purpur servers:** add the Build Blueprint server plugin (`buildblueprint-server-<version>.jar`, Minecraft 1.15 and newer) to the plugins folder.
- **Fabric, Forge and NeoForge servers:** put this same mod file in the server's mods folder.
- It never changes the world, and players without the mod notice nothing. Don't want your build shared? Settings > Extras > Share my build: OFF.

## 💬 Discord: submit your builds

Join the CosmicLogic Discord: **https://discord.gg/xD6zRFZ87P**

Made a great build? Post it in the **build-submissions** forum with the build file (.nbt, .schem, .schematic, .litematic or .mcstructure) and 3 screenshots from different angles. Accepted builds are added to the free **Templates** in game, with your name on them. It's also the place to get help, suggest features and see what's coming next.

## 🎮 Play on the creator's server

**Logic Survival** (`play.logicsurvival.fyi`) is the survival server run by the maker of this mod. **Heads up:** the mod adds Logic Survival to the end of your Multiplayer server list once, the first time it starts. If you don't want it, just delete it there - it won't come back by itself (How it works → More helpers can add it again).
