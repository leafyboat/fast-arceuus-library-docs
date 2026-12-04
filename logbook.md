# Logbook

Chronological notes on progress, findings and open questions. Newest at the bottom.

## 2026-12-04

### Research
- Read RuneLite's `kourendlibrary` plugin. Layout = one of 5 sequences × 353 start slots, books every
  22 slots. Requests are detected from the customer chat-head widget. Search results come from the item box or
  the "nothing useful" message.
- OSRS Wiki: there are three customers, all in the ground-floor hall. You can't take a new request from the customer you just
  helped. Reshuffles happen every 80-100 min. Agility railings (52/62) were added on 12 Aug 2026 and allow
  jumping from the middle and top-floor rings down to the ground.
- The Shortest Path plugin's collision map makes the middle-floor central ring look unreachable. Found the
  missing staircase (1638-1639, 3810, 1) ↔ (·, 3803, 2) in mejrs' object placements and crowdsourced
  transports. So the middle-floor ring can only be entered from the top floor.

### Build
- Scaffolded the plugin from `runelite/example-plugin` (Gradle 8.10, Java 11 target).
- Core (no client dependency): `LibraryData`, `Book`, `Customer`, `Layout`, `LayoutTracker`,
  `nav/*` (collision grid, Dijkstra with stairs and railings, per-target distance fields), `solver/*`
  (`RouteCosts`, `HeldKarp`, `TripTable`, `PolicySolver`, `Solution`, `PolicyEvaluator`, `Simulator`).
- Geometry check: all 353 slots are reachable and each has exactly one search tile. The worst one-way trip from
  Gracklebone is 97 half-ticks without railings and 59 with them.

### First results (3 layouts, agility 99, search 2 ticks)
- Exact solve takes ~3.1 s single-threaded and ~1.8 s multi-threaded. Simulation matches exact evaluation to within 0.1%.
- Travel ticks per book:

  | Strategy | Ticks/book | vs optimal |
  |---|---|---|
  | Optimal | ~28.2 | — |
  | Optimal without proactive laps | — | +1.3% |
  | Collect-all when forced (wiki strategy, perfect order) | — | +6.7% |
  | Grab nearby | — | +43% |
  | Naive | — | +71% |

- With the optimal policy, ~77% of requests are already in inventory and the player holds ~11.5 books on
  average. Lap probability climbs steeply with missing books: about 1% with 1 missing, 15% with 5, and over 50% with 8 or more.

### Open questions
- Exact bookcase search and railing jump durations in ticks need in-game confirmation. Both are configurable.
- Is the request distribution really uniform? Collect in-game samples later.
