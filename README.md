# Firefly

Client-side utility mod for Minecraft Java **1.21.11** (Fabric). Press **Right Alt** in a world to open the menu.

## Build

You need JDK 25 to build (the mod itself runs on the Java 21 that 1.21.11 uses).

- **Windows:** `gradlew.bat build`
- **macOS / Linux:** `chmod +x gradlew && ./gradlew build`

The mod is `build/libs/firefly-1.0.0.jar`. Put it in your `mods` folder with [Fabric API](https://modrinth.com/mod/fabric-api) for 1.21.11.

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

## Adding a module

1. Create a class in `module/impl` that extends `Module`.
2. Add settings with `setting(new BoolSetting(...))`, `IntSetting`, `EnumSetting` or `ColorSetting`.
3. Register it in `ModuleManager.registerAll()`.

The menu card, settings page, search and saving all work automatically.
