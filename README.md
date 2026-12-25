# Firefly

Client-side utility mod for Minecraft Java **1.21.11** (Fabric). Press **Right Alt** in a world to open the menu.

## Build

You need JDK 25 to build (the mod itself runs on the Java 21 that 1.21.11 uses).

- **Windows:** `gradlew.bat build`
- **macOS / Linux:** `chmod +x gradlew && ./gradlew build`

The mod is `build/libs/firefly-1.1.0.jar`. Put it in your `mods` folder with [Fabric API](https://modrinth.com/mod/fabric-api) for 1.21.11.

No Java installed? Push this folder to a GitHub repository. The included workflow builds it, and the jar appears under **Actions > build > Artifacts**.

## Controls

| Action | How |
| --- | --- |
| Open / close the menu | Right Alt (rebind in Options > Controls > Firefly) |
| Turn a module on or off | Click its card |
| Open a module's settings | Slider icon, or right-click the card |
| Go back | Arrow button or Esc |

## Highlighter

| Setting | What it does |
| --- | --- |
| Colour | Picker, hue bar and six presets |
| Shimmer | Lets the colour drift slightly, out of step between entities |
| Style | Glow (outline), Box, or Both. Box also shows entities in caves the game hasn't drawn yet |
| Highlight | Everyone, or NPCs only (anything missing from the tab list, plus mannequins and Citizens NPCs) |
| Box fill | How solid the box is |
| Nearest shown | Only the closest ones are highlighted. Lower it if your frame rate drops |

Your client only knows about entities the server sends it. To see further, raise `entity-tracking-range` in the server's `spigot.yml` (`players` for player NPCs) and the server's view distance.

On servers you don't run, seeing players through walls usually counts as cheating.

## Litematic Builder

Builds a `.litematic` from your inventory and mines what's in the way.

1. Open its settings and click **Import .litematic**, or drop a file onto the page.
2. Stand where the lowest north-west corner should go and click **Place here**. Adjust with **Rotate** and **Move**.
3. Click **Start building** and stay near the build. It places whatever is within reach, and a white box points to the next block when you need to move.

| Setting | What it does |
| --- | --- |
| List materials | Prints what you still need in chat, next to what you have |
| Mining | Off, Needed (only blocks in the way of a schematic block) or Whole area (also clears the schematic's air) |
| Blocks per second | Placement speed |
| Ghost opacity, Outline colour | How the preview looks. Red marks a wrong block |

Good to know:

- It works in singleplayer, and on servers where you're an operator (permission level 2 or higher).
- It doesn't walk for you, and it doesn't hide from anti-cheats. On your own server, exempt your account in the anti-cheat.
- It never breaks chests or other blocks that store data, even if they're in the way.
- It pauses while any menu is open. Your view flicks briefly when a block needs you to face a certain way.
- It skips water, lava and anything else without a block item, and doesn't fill containers, write signs, or stack candles and snow layers.

## Tests

`gradlew runClientGameTest` starts the real game, finds NPCs through a wall and builds a litematic twice. GitHub runs it on every push.

## Adding a module

1. Create a class in `module/impl` that extends `Module`.
2. Add settings with `setting(new BoolSetting(...))`, `IntSetting`, `EnumSetting` or `ColorSetting`.
3. Register it in `ModuleManager.registerAll()`.

The menu card, settings page, search and saving all work automatically.
