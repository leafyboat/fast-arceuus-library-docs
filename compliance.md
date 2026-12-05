# Compliance with Jagex and RuneLite rules

This plugin has to stay within
[Jagex's third-party client guidelines](https://secure.runescape.com/m=news/third-party-client-guidelines?oldschool=1),
RuneLite's [rejected or rolled-back features](https://github.com/runelite/runelite/wiki/Rejected-or-Rolled-Back-Features)
and the Plugin Hub rules (summarised in the template's `AGENTS.md`). This file records how. **Every
change must be checked against it.**

## What the plugin does

- **Reads** information the client already shows the player: the result of their own bookcase searches
  (item box or "You don't find anything useful here."), customer dialogue text, their inventory, their
  position, the book-shift chat message, their run energy and whether a stamina potion is active (both
  shown on the run orb).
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
| Threading rules | Solving runs on a low-priority background executor and never blocks the client thread or `startUp`/`shutDown`. It's cancelled on shutdown. |
| Config naming | Config group `fastarceuuslibrary` (specific). Keys are never renamed without a migration. |
| Logging | `log.debug` for diagnostics. `log.info` is never used per tick. The timing log (`TimingLog`) writes the player's own tile, animation, clicks and messages at debug level, only when debug logging is on (as with `./gradlew run`, not for Plugin Hub users by default). It replaces the player's name with "Player", skips clicks on other players, and the logs stay on the user's machine. |
| Licence | BSD 2-Clause, with third-party data attributed in `THIRD_PARTY_NOTICES.md`. |

## Development practice

- The assistant building this plugin does **not** operate the game client (no screen automation of
  RuneScape). In-game verification is done by the user via `./gradlew run`.
- Analysis tooling (`./gradlew analyze`) runs entirely offline on the bundled data.
- Timing measurements (`tools/TickTimings`, `tools/PlaylogCheck`) read the user's local RuneLite log
  after they play. Logs are never committed; the docs record aggregates only.
