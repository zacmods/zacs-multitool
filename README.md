# Zac's Multitool

By ZacMods. A Fabric mod for Minecraft **26.4**. One item holds your pickaxe, axe, shovel, hoe, shears and sword, and switches to the right one for whatever you hit or right-click.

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

1. Create a new GitHub repository and upload **everything in this folder**, including the hidden `.github` folder and the `gradle/wrapper/gradle-wrapper.jar` file. (Dragging the folder into GitHub's web uploader can skip hidden folders. `git push` or GitHub Desktop is safer.)
2. Open the **Actions** tab. The *build* workflow runs on every push, and you can also start it by hand with **Run workflow**.
3. When it finishes, open the run and download **zacs-multitool-jar** under *Artifacts*. Inside is `zacs-multitool-1.0.1+26.4.jar`, the mod. (The `-sources.jar` is just the source code.)

To build on your own PC instead, install Java 25 and run `./gradlew build` (`gradlew.bat build` on Windows). The jar lands in `build/libs/`.

## Installing and playing

Install **Fabric Loader 0.20.1+** for Minecraft 26.4. Put `zacs-multitool-1.0.1+26.4.jar` and **Fabric API** into your `mods` folder. On a server, the mod must be installed on both the server and every client.

## Publishing on CurseForge

- Project name: **Zac's Multitool**. The internal mod id is `zacs_multitool`; keep it the same in every future version, or existing worlds lose their Multitools.
- On CurseForge, set the loader to Fabric, the game version to 26.4, and add Fabric API as a required dependency.

## Notes

This project was written without a test build, since Mojang's servers weren't reachable from where it was made. If GitHub's build fails, the error in the Actions log points to the exact file and line.

## Minecraft versions

Each jar works with one Minecraft version (and that version's hotfixes, like 26.4.1) and one loader. The jar name ends in the version it's for, and Forge and NeoForge jars have `-forge` or `-neoforge` in their names.

| Minecraft | Fabric branch | Forge branch | NeoForge branch |
|---|---|---|---|
| 26.4 | `main` | `forge-26.4` | `neoforge-26.4` |
| 26.3 | `26.3` | `forge-26.3` | `neoforge-26.3` |
| 26.2 | `26.2` | `forge-26.2` | `neoforge-26.2` |
| 26.1 | `26.1` | `forge-26.1` | `neoforge-26.1` |
| 1.21.1 | `1.21.1` | | `neoforge-1.21.1` |
| 1.20.1 | `1.20.1` | `forge-1.20.1` | |

The Bedrock Edition add-on is on the `bedrock-edition` branch.

The 1.21.1 and 1.20.1 versions behave the same as the 26.x ones. The only difference players might notice is that on 1.20.1, a tool saved from breaking doesn't play the break sound.

To build another version, run the build on its branch (Actions tab → pick the branch), or check it out and run `./gradlew build`.

When the next Minecraft version comes out, first copy `main` to a branch named after the current version (for example `26.4`), then update `main` to the new version. Players on older versions can keep using the older files on CurseForge.
