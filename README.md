# GhostVisuals

A client-side **Fabric** mod for **Minecraft 26.2, 1.21.11 and 1.21.4** (one jar for each) that adds a liquid-glass interface, a flexible HUD and a set of visual modules. Everything is rendered on your client only; other players see nothing.

> This project was written with the help of AI assistants.

## Features

- **Main Menu**: a Liquid Glass title screen with living backgrounds (blurred album art, accent color or one of 12 moving landscapes), a mini music player, a card that takes you back to your last server or world, its own Singleplayer and Multiplayer pages with four layouts (tiles, list, cards, small tiles), search, sorting, pinning and drag to reorder, server details on hover, a reconnect button, synced song lyrics, glass versions of the server edit, direct connection, delete, connecting and disconnect screens, quick access to ViaFabricPlus, vProxyManager and In-Game Account Switcher when installed, and a button on the classic title screen to switch back.
- **Liquid Glass GUI**: translucent, blurred, animated menus and widgets. In Appearance you pick the accent color, the background (solid, blur or glass) and the layout: the category bar at the bottom, top, left or right, names under its icons, 2 to 4 modules in a row, the page the menu opens on, corner roundness and how dark the game gets behind.
- **HUD editor**: drag, hide and reset every element. Includes a Dynamic Island (media, notifications, boss bar handling, the Tab list opens below it), notification cards, Armor HUD, Enemy HUD, a glass hotbar, inventory and scoreboard, keystrokes with CPS and more.
- **Windows and Linux**: the music on the island, the lyrics and the Discord status work on both. On Linux players are read over MPRIS (Spotify, VLC, browsers and others), no extra programs needed. Flatpak or Snap versions may block access to their data.
- **Ambience**: 12 photographic, moving skies, fog (an even 0 to 100% scale), your own water color, darkness, weather and time of day (visual only).
- **Lyrics**: synced song lyrics in the HUD, plus **Lyrics 3D** that places lyrics in the world around you, at a distance you choose, with animations.
- **Particles**: configurable particle types and amounts for the map, walking, jumping and hitting: shapes, flying lines of light, or constellations whose stars join up like in the night sky.
- **ViewModel and Swing**: hand/item position and custom sword swing animations.
- **Movement**: AlwaysSprint and similar helpers (disabled by Safe Mode).
- **Safe Mode**: on by default and back on when you join a different server. It blocks modules that could be considered an unfair advantage on servers. Each of them keeps its own record, shown under its name, of being switched on since the game started.
- **Name Changer**: shows a different nickname for you on your screen.
- **Kill Effects**: what happens to players you see die: a glowing angel, lightning, a ghost, a ragdoll or a blocky chess bishop that flies in from afar and knocks them into a ragdoll, or Tung Tung Tung Sahur, who runs up and bats them away.
- **Cosmetics**: a page in the menu with things to wear, each with its picture. Melee has 33 knives (karambit, butterfly and M9 Bayonet in 11 styles) that replace the look of your sword, with your own skin on the hand and draw, inspect and attack sounds. Capes has 24 Mojang capes and your own (also transparent). Skins takes a player name, a PNG file or one of the nine Minecraft skins, with a live view of your character. All of it is visible only to you. On your back has white wings, pink wings, a backpack, a kite on a string that follows you around and a bunch of five balloons.
- **Emotes**: hold B, point at one of 16 dances and let go. A few steps do not stop a dance, a longer walk does.
- **Hit Sounds**: separate sounds for hits, crits and sweeps, with custom `.ogg` support.
- **Fake Player**: a client-side dummy to practise on.
- **OldWalkingAnimations**: legs and arms stay still while you walk, so the character glides as if standing. Drawing only.
- **Crosshair**: draw your own crosshair pixel by pixel, with lines, shapes, fill, mirror, undo, any color, 14 ready ones and a code to share it.
- **Zoom**: hold a key (C by default) and scroll to change the distance.
- **Updates**: once per start the mod checks ghostvisuals.xyz for a newer version and asks whether to download it. Nothing is downloaded without your agreement, and the check can be switched off in Appearance.
- **Language**: English by default, Polish in Appearance > Layout.
- **Smart Chat**: joins repeated messages into one with a counter, copies a line with one click and highlights your nick. The message itself is never changed.
- **Game Font**: changes the font of the whole game to Inter, Jakarta or your own `.ttf` or `.otf` file from `config/ghostvisuals/fonts`. Letters the font lacks and server icons stay from Minecraft.
- **Combat and Scoreboard**: combat timer next to the Dynamic Island, read from the action bar, the boss bar or the chat of the server (Polish and English), and a glass scoreboard.
- **GhostVisuals online**: a small ghost next to the nicks of other GhostVisuals players, above the head and in the player list, plus the player counter on the website. The game asks once; nothing is sent until you agree, and the switch is in the menu (three dots). It sends a hash of your player ID and of the IDs of nearby players, never nicks or the server address.
- **Configs**: named sets of all your settings with auto save, renaming, and 8-character codes to share them with friends. An imported config keeps the name its author gave it.
- **Chat commands**: `,ghostvisuals` (or `,gv`) with Tab hints. `config list/load/unload/save/create/delete/share/import`, `menu`, `hud`, `look`, `color`, `bar`, `scale`, `fog`, `bossbar`, `safemode` and `online`. They are handled in your game and never sent to the server; `,gv help` lists them.

## Download

Get the newest jar for your Minecraft version from [ghostvisuals.xyz](https://ghostvisuals.xyz/#dl) and put it in your `mods` folder together with Fabric API.

## Requirements

- Fabric Loader and Fabric API for your game version, and one of these:

| Minecraft | Java | Fabric Loader |
| --- | --- | --- |
| 26.2 | 25 | 0.20.0 or newer |
| 1.21.11 | 21 | 0.16.10 or newer |
| 1.21.4 | 21 | 0.16.10 or newer |

## Build

```bash
./gradlew build
```

Building needs Java 25. `build/libs/` then holds one jar per Minecraft version (`ghostvisuals-<version>-mc<game>.jar`), put the one for your game in your `mods` folder. The jar without `-mc` holds all three and is only there for the updater of older releases. How the versions are made from one code base is described in [versions/README.md](versions/README.md).

## Versioning

`major.minor.patch`, where the patch number goes from 0 to 11 and then the minor number increases (for example 1.4.11 is followed by 1.5.0).

## Contributors

- [@DzuulkaKulka](https://github.com/DzuulkaKulka): owner, ideas and testing
- Claude (Anthropic): code
- Codex (OpenAI): code

## Credits

- Karambit: [model by Yukio (Sketchfab)](https://sketchfab.com/3d-models/karambit-cs2-reference-73735690ee6347c08df1484f258745d8), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/), modified.
- M9 Bayonet: [model by lokeig (Sketchfab)](https://sketchfab.com/3d-models/m9-bayonet-0abbb362974247478e99fefdea086cea), [CC BY-NC 4.0](https://creativecommons.org/licenses/by-nc/4.0/), modified. Noncommercial use only.
- Menu photos enlarged with [4xBHI_dat2_real by Philip Hofmann](https://github.com/Phhofm/models/releases/tag/4xBHI_dat2_real), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).

## License

MIT, see [LICENSE](LICENSE). The third-party models listed in Credits keep their own licenses. The files in `src/main/resources/assets/m9` are CC BY-NC 4.0, not MIT.
