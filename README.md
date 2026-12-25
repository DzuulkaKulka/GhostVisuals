# GhostVisuals

A client-side **Fabric** mod for **Minecraft 26.2** that adds a liquid-glass interface, a flexible HUD and a set of visual modules. Everything is rendered on your client only; other players see nothing.

> This project was written with the help of AI assistants.

## Features

- **Main Menu**: a Liquid Glass title screen with living backgrounds (blurred album art, accent color or an Ambience sky), a mini music player, a card that takes you back to your last server or world, its own Singleplayer and Multiplayer pages with four layouts (tiles, list, cards, small tiles), search, sorting, pinning and drag to reorder, server details on hover, a reconnect button, a planet you can poke with the mouse, synced song lyrics, glass versions of the server edit, direct connection, delete, connecting and disconnect screens, quick access to ViaFabricPlus, vProxyManager and In-Game Account Switcher when installed, and a button on the classic title screen to switch back.
- **Liquid Glass GUI**: translucent, blurred, animated menus and widgets.
- **HUD editor**: drag, hide and reset every element. Includes a Dynamic Island (media, notifications, boss bar handling), notification cards, Armor HUD, Enemy HUD, a glass hotbar, inventory and scoreboard, keystrokes with CPS and more.
- **Ambience**: custom sky, fog, darkness, weather and time of day (visual only).
- **Lyrics**: synced song lyrics in the HUD, plus **Lyrics 3D** that places lyrics in the world around you with animations.
- **Particles**: configurable particle types and amounts for the map, walking, jumping and hitting.
- **ViewModel and Swing**: hand/item position and custom sword swing animations.
- **Movement**: AlwaysSprint and similar helpers (disabled by Safe Mode).
- **Safe Mode**: blocks modules that could be considered an unfair advantage on servers.
- **Skin Changer**: custom skin and capes (including transparent ones), visible only to you.
- **Name Changer**: shows a different nickname for you on your screen.
- **Kill Effects**: players you see die turn into glowing angels that rise on wings and fade away.
- **KnifeChanger**: your sword looks and moves like a karambit, a butterfly knife or an M9 Bayonet, with your own skin on the hand, 11 styles and sounds.
- **Hit Sounds**: separate sounds for hits, crits and sweeps, with custom `.ogg` support.
- **Fake Player**: a client-side dummy to practise on.
- **Combat and Scoreboard**: combat timer next to the Dynamic Island and a glass scoreboard.
- **Configs**: named sets of all your settings with auto save, renaming, and 8-character codes to share them with friends.

## Requirements

- Minecraft 26.2
- Fabric Loader 0.20.1 or newer
- Fabric API
- Java 25

## Build

```bash
./gradlew build
```

The jar is written to `build/libs/`. Put it in your `mods` folder.

## Versioning

`major.minor.patch`, where the patch number goes from 0 to 11 and then the minor number increases (for example 1.4.11 is followed by 1.5.0).

## Contributors

- [@DzuulkaKulka](https://github.com/DzuulkaKulka): owner, ideas and testing
- Claude (Anthropic): code
- Codex (OpenAI): code

## Credits

- Karambit: [model by Yukio (Sketchfab)](https://sketchfab.com/3d-models/karambit-cs2-reference-73735690ee6347c08df1484f258745d8), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/), modified.
- M9 Bayonet: [model by lokeig (Sketchfab)](https://sketchfab.com/3d-models/m9-bayonet-0abbb362974247478e99fefdea086cea), [CC BY-NC 4.0](https://creativecommons.org/licenses/by-nc/4.0/), modified. Noncommercial use only.

## License

MIT, see [LICENSE](LICENSE). The third-party models listed in Credits keep their own licenses. The files in `src/main/resources/assets/m9` are CC BY-NC 4.0, not MIT.
