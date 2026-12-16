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

### Planner, plugin and tests
- `core/plan`: `Planner` plans from the player's actual tile (D-008). It covers four cases: deliver a
  held request, fetch with an optimal subset and order, choose the next customer (never the last one
  helped), and the heuristic fallback while the solve runs (D-009).
- Plugin layer: `RouteService` (background solver and planner threads, immutable snapshots), event
  handling in `FastArceuusLibraryPlugin`, and three overlays (world path and bookcase numbers, minimap,
  info panel). See [design/architecture.md](design/architecture.md).
- 27 unit tests across 6 suites, all passing. Writing them corrected one research note: the bookcase
  data has **five** duplicated physical bookcases (348 physical), not six.

### Full analysis (24 layouts each)
- [Agility 99](analysis/agility-99.md): optimal 27.9 travel ticks/book (~177 books/h). Compared with
  optimal, no proactive laps is +1.3%, collect-all +6.7%, grab-nearby +42%, naive +73%.
- [Agility 1](analysis/agility-1.md): optimal 30.4 ticks/book (~165 books/h). Compared with optimal,
  collect-all is +6.0% and naive +77%. Railings save ~8% under the optimal policy.
- Without railings the optimal policy laps less often (7.6% of deliveries versus 12.6%) but collects
  more per lap (4.6 books versus 3.5). Climbing stairs makes a lap's fixed cost higher.
- The decision rule is about how many books are missing after a delivery. With railings, a lap is
  rarely right with 4 or fewer missing (<9%), and with 8 or more it usually is (>50%). Without
  railings the switch happens later, at about 8-9 missing. The exact choice depends on which books
  are missing and where they are, which is why the plugin solves it per state.
- Solving takes ~1.9-2.0 s per layout with 6 threads. Monte Carlo simulation agrees with exact
  evaluation to within 0.22% on all 48 layout runs.

### Open questions (carried over)
- In-game confirmation of the search, stair and railing tick costs, and of the dialogue detection strings.
- Whether requests are uniformly distributed.

### First in-game test: request not detected
- Symptom: with an active request from Gracklebone, the plugin said "ask Villia".
- Cause: the client log showed the dialogue *was* read ("Speech of King Byrne I, on the occasion of his
  coronation."), but `Book` only knew short names ("Byrnes Coronation Speech"). The lookup failed, so the
  plugin assumed there was no request. The full titles are now taken from RuneLite's Kourend Library plugin.
- Second gap: a request made before the plugin started was never seen, and "no request seen" was
  treated as "no request". Added `RequestTracker` (D-010). It has an unknown state, uses the
  "helping someone else" lines and saves state per profile. Exact customer lines come from the OSRS
  Wiki transcripts for Villia, Professor Gracklebone and Sam.
- Jagex account login in the dev client: use the built-in **Jagex Accounts** sidebar panel. The legacy
  `~/.runelite/credentials.properties` held stale tokens (401), so it was removed.
- 41 unit tests pass.

### In-game feedback round
- Search hints were nearly invisible at the start, because every bookcase has about a 5% chance of holding a book. They now use their own colour, with brightness relative to the likeliest bookcase in view. Searched bookcases are marked with the result.
- Showing every stop of the trip at once was confusing. The plugin re-plans after every search, so only the next stop is needed. Now the default view shows the next stop, its path, and one "Trip"/"Lap" summary line (book count, where it ends, time). The old view is behind **Show full route**.
- First real session: 7 books at 202/h against a model optimum of 186/h. The sample is too small to judge whether the 6-tick dialogue estimate is too high.
- Drawn paths zigzagged because the Dijkstra fields break ties arbitrarily. Walking stretches are now
  redrawn with the game's route-finder order (D-012), and tests check that paths match a reference
  search and stay shortest.
- About a tick of lag before the next stop appeared. The plugin only processed changes on `GameTick`,
  and the path to the next stop was redrawn on the tick after that. Now search results and dialogue are
  read every client frame, changes go to the planner immediately, and each plan carries its own
  first-leg path. A re-plan takes ~0.2 ms (worst ~1.7 ms), so the next stop shows within a frame of the
  book landing in the inventory.
- Question from testing: "do only a few bookcases ever hold books?" No. Each of the 343 ordinary
  bookcases holds a requestable book in 75 of 1,765 layouts (~4%), and the 5 duplicated ones in 150 (~8.5%).
  The same ones kept coming up empty because testing stayed on one unshuffled layout. Searching
  bookcases in list order (mostly along the walls) finds the first book in ~13 searches on average,
  versus ~22 in random order.
- Added per-world layout memory (D-013) so restarts and relogs don't require finding the layout again.
  52 tests pass.
- Measured resource use, for players on weaker hardware. The test machine was an M5 Max. To stand in for a
  weak CPU, the same code ran restricted to one efficiency core (`taskpolicy -c background`,
  `-XX:ActiveProcessorCount=1`):
  - Full solve, once per newly found layout, on low-priority background threads: ~2.7 s with 2 threads
    on the M5 Max, and ~13 s on one efficiency core. A heuristic route is shown while it runs.
  - Re-plan, on the background planner thread, whenever the player moves or the state changes:
    ~1.8 ms (M5 Max) and ~6 ms (efficiency core).
  - Client-thread work per new player tile: ~15 µs (M5 Max) and ~75 µs (efficiency core) to redraw the
    walked path. Occasionally a distance field to an uncached bookcase is also built, 0.2–0.6 ms.
  - Memory: ~9 MB retained, and it runs fine with a 128 MB heap cap.
- In game: a relog on world 538 restored the remembered layout, and the optimised route was ready
  ~3 s after login. The session before it delivered 55 books at ~167/h, against ~172/h modelled for
  that layout.
- Info box: lines were measured in RuneLite's font (16 pt; 182 px available in the 190 px panel).
  Three wrapped: "Request: Transport for Gracklebone", "Lap: N books, ask Gracklebone ~Xs", and
  full-route "Then: restock 12, ask Gracklebone". Each is now split into two lines ("For", "Then ask",
  "Then restock").
- Layout memory was written to config on every found book (57 writes in a 19-minute session). It's
  now written at most once a minute, plus on logout or hop. A new layout or a shuffle is still saved
  at once. 53 tests pass.

### Guided search, reward books, potions (2026-12-04)
- Asked for: optimised guidance while finding the layout; highlighting reward books when there's time
  to read them on the way; highlighting energy potions below a threshold.
- **Guided search (D-014).** `SearchGuide` picks the bookcase with the most information per tick.
  `tools/SearchGuideCompare` compared five rules over 253 layouts × 11 starts. The chosen rule finds the
  layout in 59 ticks (35 s) on average, against 64 for "nearest bookcase" and 75 for an index-order
  sweep. That overturns the earlier note that sweeping by index is best: it needs about as many
  searches but walks much further. Looking ahead (a rollout of the best 6) gained only half a tick.
- **Held books show up (D-015).** The simulator first suggested that finding the layout while holding 11
  books takes ~240 ticks, because the tracker treated a held book's bookcase as possibly empty. A
  session log disproves that premise ("You find: ... You already have a copy."), and RuneLite's plugin
  agrees. The tolerance is gone, so empty searches now rule out more.
- The same log shows 26 empty searches and 2 finds to locate the layout after a fresh login
  (about 80 s). The guide averages about 14 searches and 35 s from scratch.
- **Inventory hints (D-016).** Game facts checked on the OSRS Wiki: energy potions restore 15% since
  19 Aug 2026, a second stamina dose only resets its 2-minute timer, and dark manuscripts are gone.
  Extended stamina and extreme energy potions aren't in RuneLite API 1.13.9, so they aren't recognised
  yet.
- Added `NavGraph.distancesFrom` (forward Dijkstra) for the guide's travel times. A test checks it
  against the backward fields, including the one-way railing jumps. 65 tests pass.
- In-game feedback on the inventory hints: the potion box went on the right item (the fewest
  doses), but the filled square looked off-centre and tinted the potion. Both hints also blinked on and
  off. Changes (D-016): the highlight is now the item's own outline; a highlighted potion stays
  highlighted until it's drunk; reward books are highlighted for a whole fetch trip (first bookcase
  to search until the next customer), as suggested in testing, instead of on long legs. The
  "Read on runs of (tiles)" setting is gone. 66 tests pass.
- Confirmed in game: all three features work. In a 7.5-minute session on
  world 538, the remembered layout was restored at login, 20 reward books were read, and the log shows
  no errors from this plugin. The only exception came from RuneLite's NPC Aggression Timer plugin, at
  login.

### Timing model checked against play (2026-12-04)
- Asked for: do the model's timing assumptions and its books/hour limit match play? The model should
  assume tick-perfect play, but its action times should be real.
- `tools/PlaylogCheck` replays a session's chat log against the model for the same path. With the old
  guesses, the 55-delivery session on layout 586 ran 170 books/hour against 174 for the same path;
  the gap sat on legs touching a bookcase. The log's 1-second timestamps can't separate game timing
  from reaction time, so the plugin got a tick-stamped timing log (`TimingLog`, debug only) and
  `tools/TickTimings` to read it.
- Two short sessions measured every action (game-mechanics.md, "Action timings"): search 3 ticks (the
  model said 2), stairs 2 (as modelled), railing jump 8 from the top floor and 6 from the middle (the
  model said 3), dialogue 3 per book (the model said 6). The model also let runs end half way through a
  tick. All fixed in D-017; the defaults now come from `core/Timing`.
- New ceiling, 24 layouts at Agility 99: 182 books/hour (was 177). Replayed with the new model, the
  long play session ran at 96% of the tick-perfect rate for the same path (170 vs 177 books/hour).
- With the measured times the guided layout search averages 79 ticks (47 s) from scratch, up from 59;
  the ranking of the search rules is unchanged (D-014). The Library Autopilot comparison and the
  strategy reports in docs/analysis were rerun too. The README has a performance section with a chart
  (`tools/StrategyChart`, light and dark SVGs).
- Found on the way: reading reward books as you reach a bookcase delays the search until you stop
  (once, 5 ticks). Customers use a "Help" option, not "Talk-to".

### Experience chart, CLAUDE.md (2026-12-04)
- The README now has an experience-per-hour chart and table (`tools/XpChart`): at the 182 books/hour
  ceiling, 2,730 Magic XP/hour per Magic level (270,270 at 99) or 910 Runecraft XP/hour per level
  (90,090 at 99). Formula re-checked on the OSRS Wiki: 15 × Magic level or 5 × Runecraft level per book,
  unchanged since 10 Jan 2024.
- Removed the README's notes on informal play sessions: they weren't controlled measurements.
- Added `CLAUDE.md` with the project's working rules for Claude.

### Player-state factors (2026-12-05)
- Asked for: the plugin minimises the long-run time per book for the current layout. Does that hurt a
  session of an hour? Should Agility, potions and anything else the client shows feed the solve, so
  it's optimal for the player's actual state rather than an average?
- New `tools/StateFactors`: the exact optimum for a session of exactly K books by backward induction,
  and policies solved under other conditions played against each other. Report in
  analysis/state-factors.md.
- Session end: a fixed ~49 ticks (~1.5 books) per session at any length beyond about 20 books, 0.8% of
  an hour. Agility: 2.6% if ignored, already modelled. Out of energy: the best policy is the walking
  one, within 0.2% of the running one, though the rate drops to about 147 books/hour. Search speed: no
  effect on the policy.
- None of these is worth modelling (D-018). An end-of-session setting isn't worth the
  extra input.

### Plugin Hub preparation (2026-12-05)
- Researched the Plugin Hub process: a PR to `runelite/plugin-hub` naming the repo and a commit; CI
  builds only `src/main` with `build=standard`; an AI review bot works alongside human reviewers and
  skips plugins over 200k tokens (comments, resources and tests not counted). Ours is far below that.
- Trimmed what ships (D-019): research code and the timing log moved to `src/test`, the solver runs on
  one thread, and the timing and thread settings are gone. Tool output is unchanged: the regenerated
  strategy reports match the committed ones except for the dropped solve-time line.
- Credits brought in line with the licences: original headers on the files copied from RuneLite,
  full licence texts in `THIRD_PARTY_NOTICES.md`, a thanks section in the README, and `LICENSE` in the
  Hub's wording. Added `build=standard` and `version=1.0.0`.
- Submission checklist and draft PR text in [release.md](release.md).
- Added the Hub icon: `icon.png`, 48×72 with a transparent background.
- `./gradlew run` now loads only the plugin; `./gradlew run -Ptiming` adds the timing log.
- In-game check of the trimmed build: one plugin in the list, the three settings sections, the
  remembered layout restored at login and solved about 4 s later (including the map graph), and
  requests, deliveries, searches and reward-book reads all tracked. No warnings or exceptions in the
  client log. Tagged `v1.0.0`.

### Kourend Library conflict; 1.0.1 and 1.0.2 (2026-12-05)
- The Plugin Hub page broke the dark-mode charts: it rewrites `<img src>` and links to GitHub at the
  pinned commit, but not `<source srcset>`. The dark sources now use absolute URLs (release.md).
  Tagged `v1.0.1`, as a lightweight tag by mistake; release tags can't be replaced.
- Running Kourend Library alongside this plugin is cluttered: doubled tiles and labels, two boxes in
  the top left, and its hint arrow contradicting the route. The plugin now declares a conflict with it,
  so RuneLite switches it off (D-020). Feature parity with Kourend Library is tracked in issue #1.
- Version 1.0.2. In-game check: Kourend Library was off at launch and drew nothing in the library;
  switching it on turned this plugin off, and switching this plugin back on turned it off again. No
  warnings or exceptions from this plugin.

### Layout spread and world hopping (2026-12-06)
- All 1,765 layouts solved at Agility 99 (`analyze --layouts 1765`): optimal 171-202 books/hour, mean
  184, 10th-90th percentile 177-192. A hop pays when (184 − rate) × time left on the layout beats the
  layout search (79 ticks, D-014) plus an earlier next reshuffle: below about 180 books/hour (README).

### Docs in their own repository; 1.0.3 (2026-12-06)
- Moved `docs/` with its history to this repository (D-021). The plugin repository ignores `docs/`,
  and its README links here. Version 1.0.3 holds only this move and the docs changes since 1.0.2.

### World hops: not built (2026-12-07)
- Asked for: a "Hop worlds" recommendation when a hop beats staying on a slow layout (issue #6). Built
  on a branch (a red tile under the player in place of the route, an info-box line and a setting),
  then dropped before merging (D-022).
- `analysis/world-hop.py`, over all 1,765 layouts per Agility tier: with tick-perfect play the best
  rule leaves about a third of layouts and gains 0.95% at Agility 62+ (2.4% without railings). A
  player 1.8 s per action slower gains nothing from that rule and a slower one loses, and a hop pays
  only if the player keeps going for another 14-40 minutes. The rates are in
  `analysis/world-hop-rates.tsv`.
- Running the search guide over D-014's sample for each running tier took 78.6-78.8 ticks, as D-014
  measured (79).

### Route stability (2026-12-07)
- With Show full route on, the next step sometimes changed right after a search. Every case was the
  requested book picked up mid-trip: a fixed rule walked straight to the customer and dropped the rest
  of the trip, about 12 times per 100 books and ~2% of books/hour. Held requests are now planned like
  any other (D-023); no route changes after a search in `analysis/route-stability.md`.
- Still open: the next step shown before a hand-in changes after it in 11-13% of hand-ins (about 23%
  with customers wandering), because it's planned for the spot next to the customer. Fixed by D-024.

### Next step at a hand-in (2026-12-07)
- The next step shown before a hand-in is now planned from where the walk to the customer ends, by the
  same planner as the plan after it, and a held book is handed over in the conversation (D-024). Paths
  go to the customer where they stand and are redrawn, not re-planned, when they move.
- `analysis/route-stability.md`: the next step changes at no hand-in with customers on their spawn
  point or seen; 6.0% of hand-ins when every customer moves unseen after the route was planned.
- Released as 1.0.4 (D-023 and D-024), after an in-game check.

### Memory review (2026-12-16)
- Reviewed memory use, measuring the core classes outside the client. No leaks: every cache has a
  cap and the search history is cleared on a reshuffle. At most ~10 MB was held, 1.3% of the
  launcher's default 768 MB heap, and a full solve runs in a 16 MB heap.
- The bookcase distance-field cache now keeps 16 fields instead of 48, enough for one layout. A new
  layout shares almost no bookcases with the last, so the extra fields were rarely reused. The cap
  is 4 MB lower (32 × 128 KB), and an evicted field is rebuilt in under a millisecond on the
  background thread.
- Turning the plugin off now frees the route service. RuneLite keeps a disabled plugin, so the solved
  layout and its caches (6-10 MB) stayed until the client restarted. `RouteService.shutdown` also
  takes the lock, so it always cancels the newest solve; before, it could miss one started at the
  same moment, which then ran to the end.
- Left as they are: each plan allocates ~2.8 MB of Held-Karp tables sized for all 15 books, and the
  navigation graph is built while holding the service lock (8-22 ms, once per settings change).
- Added `PluginLifecycleTest`, the first test of the RuneLite side: the real plugin against a mocked
  client, client thread and config, set up like RuneLite's own plugin tests (Mockito and Guice's
  `BoundFieldModule`, test-only). It fails on the old shutdown code, so the fix is checked without
  the client. 72 tests pass.
- Added `BehaviourTest`, which pins what the plugin decides (D-025). Its digests were taken with the
  48-field cache and the 16-field cache matches them, so the trim changes no route. Swapping two
  directions in the game's path order fails it, in the plans and paths only. 75 tests pass.

### Checks that enforce the rules (2026-12-16)
- The tests are now enforced rather than written down (D-026): a CI workflow on pull requests and
  pushes to `main`, and a ruleset that requires its checks with no bypass. GitHub Actions was off for
  the repository; it is on, limited to the three actions the workflow uses, pinned by commit. Earlier
  versions also had a Claude Code hook, then a git hook, before a commit; both went, since only the
  pull request gate covers everyone.
- No new comments in Java code (D-027), as the workflow's `comments` job. Checked against history: it
  flags comments added in past commits and passes the shutdown branch; a URL in a string and a moved
  comment pass, an edited or new comment fails. It replaced a Java checker with its own lexer.

### Doubled bookcases (2026-12-16)
- Turning the plugin off and on mid-route on 1.0.4 left the route stuck on one bookcase. The layout put two
  books in one doubled bookcase and the game gave only one; the plugin assumes both, so no search corrects
  it. Filed as [#12](https://github.com/leafyboat/fast-arceuus-library/issues/12), waiting on where the
  other book is.
