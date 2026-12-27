# Zac's Multitool

By ZacMods. A Minecraft Forge mod for Minecraft **1.20.1**. One item holds your pickaxe, axe, shovel, hoe, shears and sword, and switches to the right one for whatever you hit or right-click.

## In game

**Crafting** (shaped):

```
 . I .
 L S L        I = iron ingot, L = leather, S = stick
 . I .
```

**Loading tools.** This works like a bundle, in any inventory screen:

- Pick up a tool and **left-click it onto the Multitool** to load it. If a tool of that type is already inside, the two swap and the old one ends up on your cursor.
- **Right-click the Multitool** with an empty cursor to take out the last tool.
- Or hold the Multitool on your cursor and **right-click a tool** to load it, or **right-click an empty slot** to drop the last tool there.

It holds one of each type: pickaxe, axe, shovel, hoe, shears, sword. Anything tagged as one of these works, including tools from other mods.

**Using it.** Just hold it and play:

| You do | It switches to |
|---|---|
| Left-click a block | The fastest tool that gets the drop. Shears win on leaves, cobwebs, grass, vines and wool. |
| Look at or hit a mob | Sword, or axe if you have no sword |
| Right-click grass or dirt | Hoe (till). **Sneak** + right-click picks the shovel (path) instead. |
| Right-click a log, wood or copper | Axe (strip, scrape, remove wax) |
| Right-click a campfire, podzol or mycelium | Shovel |
| Right-click a pumpkin, beehive or sheep | Shears |

When it switches, the Multitool actually *becomes* that tool, the real item with its own enchantments and durability. Fortune, Silk Touch, Efficiency, Unbreaking and Mending all work as normal. Hover over it to see everything inside. It folds back into the Multitool when you switch hotbar slots or open an inventory.

**Durability.** Each tool keeps its own durability. By default a tool is never allowed to break: at 1 durability left, the Multitool puts it away and skips it until you repair it. Mending only repairs the tool currently in your hand.

## Settings

The file `config/zacs_multitool.json` is created the first time you launch:

```json
{
  "protectToolsFromBreaking": true,
  "switchToWeaponForMobs": true
}
```

- `protectToolsFromBreaking`: set to `false` to let tools break. The other tools are kept either way.
- `switchToWeaponForMobs`: set to `false` if you don't want it pulling out the sword when you look at a mob.

The block lists live in `data/zacs_multitool/tags/block/` (`prefer_shears`, `right_click/hoe`, `right_click/shovel`, `right_click/axe`, `right_click/shears`). A data pack can add to them.

## Building the .jar on GitHub

Every push builds the mod. Open the **Actions** tab, open the newest *build* run for this branch and download **zacs-multitool-forge** under *Artifacts*. Inside is `zacs-multitool-forge-1.0.0+1.20.1.jar`, the mod.

The same run also starts the mod in a real server and a real client, and checks the tool rules, saving, breaking and switching tools.

To build on your own PC instead, install Java 17 and run `./gradlew build` (`gradlew.bat build` on Windows). The jar lands in `build/libs/`.

## Installing and playing

Install **Minecraft Forge 47.2.0 or newer** for Minecraft 1.20.1 and put `zacs-multitool-forge-1.0.0+1.20.1.jar` into your `mods` folder. Nothing else is needed. On a server, the mod must be installed on both the server and every client.

## Minecraft versions

Each jar works with one Minecraft version and its hotfixes. The jar name ends in the version it's for.

| Minecraft | Forge branch | NeoForge branch | Fabric branch |
|---|---|---|---|
| 26.4 | `forge-26.4` | `neoforge-26.4` | `main` |
| 26.3 | `forge-26.3` | `neoforge-26.3` | `26.3` |
| 26.2 | `forge-26.2` | `neoforge-26.2` | `26.2` |
| 26.1.2 | `forge-26.1` | `neoforge-26.1` | `26.1` |
| 1.21.1 | | `neoforge-1.21.1` | `1.21.1` |
| 1.20.1 | `forge-1.20.1` | | `1.20.1` |
