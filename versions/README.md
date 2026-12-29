# Game versions

GhostVisuals runs on Minecraft **26.2**, **1.21.11** and **1.21.4**. All of them come out of one build, one jar for each.

The code in `src/` is written for the newest game (26.2). Everything here only says what is different in the older ones. A new module therefore goes into `src/` once and shows up in all three.

## How the older versions are made

`gradle/legacy.gradle` copies `src/` to `versions/<game>/build/port`, in this order:

1. `//#if 26.2 1.21.11` ... `//#else` ... `//#endif` in the shared code keeps only the lines of that game. Lines that 26.2 does not use start with `//$ `. Blocks cannot be nested.
2. `rename.txt` replaces names, one `regular expression => replacement` per line. `[FileName|OtherFile]` limits the rules below it to these files, `[*]` ends that.
3. `java/` and `resources/` hold whole files that replace a shared one or exist only in that game. `com.ghostvisuals.compat` has small stand-ins for classes the older game does not have.
4. `skip.txt` lists shared files the game does without.
5. `shader_folder` in `gradle.properties` moves the shaders.

Never edit `build/port`, it is written again on every build.

## Building

```bash
./gradlew build                        # build/libs/ghostvisuals-<version>-mc<game>.jar, one per game
./gradlew :mc1.21.4:runClient          # start one older version
./gradlew runClient                    # start 26.2
```

The jars with `-mc<game>` in their name are plain mods with the code right inside (task `singles`). The one without it is a wrapper (`gradle/universal/fabric.mod.json`) with one mod per game in `META-INF/jars`. Fabric Loader picks the one that fits the running game. It is only for the updater of 1.14.11 and older, which knows no other file.

## With every update

- Start all three versions, not just 26.2. Compiling is not enough: hooks into the game (mixins) are only checked when it runs.
- Do not look up Minecraft classes, methods or fields by their name in a string. The names differ in the released 1.21.x game. Use the access widener.
- New entries in `ghostvisuals.client.mixins.json` and `ghostvisuals.accesswidener` have to be added to the copies in `versions/<game>/resources` too.
- When a 1.21.4 or 1.21.11 method does more than its 26.2 counterpart, cancelling it skips that extra work too. Look at both before you reuse a hook (`swingArm` in 1.21.4 also places the hand).
- Files in `assets` that are the same for all three games are stored once in the wrapper (task `splitParts`).
