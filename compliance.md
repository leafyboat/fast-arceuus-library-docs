# Compliance with Jagex and RuneLite rules

This plugin has to stay within
[Jagex's third-party client guidelines](https://secure.runescape.com/m=news/third-party-client-guidelines?oldschool=1),
RuneLite's [rejected or rolled-back features](https://github.com/runelite/runelite/wiki/Rejected-or-Rolled-Back-Features)
and the Plugin Hub rules (summarised in the template's `AGENTS.md`). This file records how. **Every
change must be checked against it.**

## What the plugin does

- **Reads** information the client already shows the player: the result of their own bookcase searches
  (item box or "You don't find anything useful here."), customer dialogue text, their inventory, their
  position and the customers' positions, the book-shift chat message, their run energy and whether a
  stamina potion is active (both shown on the run orb).
- **Computes** routes locally from shipped static data (map collision, stairs).
- **Draws** overlays (tiles, path lines, labels), an info box, and boxes around inventory items (reward
  books to read, a potion to drink). The scope is the same as RuneLite's built-in Kourend Library plugin,
  the Hub's Shortest Path plugin, and RuneLite's Inventory Tags. The player still clicks the item; the
  plugin never changes its menu entries.

## What it never does

| Rule | How we comply |
|---|---|
| No input injection, automation, or auto-typing | No `Robot`, no synthetic mouse or keyboard events, no chat input. The player clicks everything. |
| No menu entries that send actions to the server | The plugin doesn't add, remove, reorder or rename menu entries. |
| No changes to click zones or interfaces | Overlays only. No widget is hidden, unhidden, moved or resized. |
| No network calls / exposing player data | The plugin makes no HTTP requests, and all data is bundled. |
| No reflection, JNI/JNA, Unsafe, external processes, dynamic code loading, Java serialization | None used. Resources are plain binary or TSV, parsed by hand. |
| No crowdsourcing data about other players | Only the local player's own observations are used. |
| Combat / boss / PvP restrictions | Not applicable (skilling minigame). |
| Threading rules | Solving and planning run on two single-thread, low-priority background executors and never block the client thread or `startUp`/`shutDown`. A solve is cancelled through a flag it checks between sweeps; executors are shut down with the plugin. No `Thread.interrupt`. |
| Config naming | Config group `fastarceuuslibrary` (specific). Keys are never renamed without a migration. |
| Logging | `log.debug` for diagnostics: layout changes, solve results, customer dialogue. `log.info` is never used per tick. The tick-stamped timing log is a separate developer-only plugin in `src/test` (`TimingLogPlugin`) that never ships (D-019). |
| Other plugins | The plugin never reads or changes another plugin's settings. It declares a conflict with Kourend Library (`PluginDescriptor.conflicts`, D-020), so RuneLite's own plugin manager switches that plugin off while this one is on; the player can switch it back, which switches this one off. |
| File and resource access | No file I/O. Settings, pending requests and recent layouts are stored through RuneLite's `ConfigManager`. Static data is read from the plugin's own classpath resources. |
| Licence | BSD 2-Clause, the Plugin Hub's `LICENSE` text with our name. Copied files keep their original BSD 2-Clause headers, and every source is listed with its licence in `THIRD_PARTY_NOTICES.md`. |

## Plugin Hub packaging

- `runelite-plugin.properties` sets `build=standard`: the Hub replaces our Gradle files and compiles only
  `src/main/java` and `src/main/resources` against the RuneLite client. The plugin has no third-party
  dependencies.
- Tests, research tools and the timing log plugin stay in the repository and are never packaged. The
  docs are in their own repository (D-021). The shipped code is about 5,700 lines, well inside the review bot's limits.

## Development practice

- Development tools never operate the game client (no screen automation of RuneScape). In-game
  checks are done by a person playing, via `./gradlew run`.
- Analysis tooling (`./gradlew analyze`) runs entirely offline on the bundled data.
- Timing measurements (`tools/TickTimings`, `tools/PlaylogCheck`) read a local RuneLite log after a
  play session with the developer timing log loaded (`./gradlew run -Ptiming`). It replaces the player's name with "Player" and
  skips clicks on other players. Logs are never committed; the docs record aggregates only.
