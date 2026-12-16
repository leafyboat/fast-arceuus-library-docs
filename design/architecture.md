# Architecture

How the code is organised and how data flows at runtime. For the maths, see
[optimization-model.md](optimization-model.md). For why things are the way they are, see
[../decisions.md](../decisions.md).

## Layers

```
com.fastarceuuslibrary
├── core/                 pure Java, no RuneLite types; unit-tested headlessly
│   ├── LibraryData       353 bookcase slots, 5 sequences, coordinate lookups
│   ├── Book, Customer    the 16 books (15 requestable) and the 3 customers
│   ├── Layout            (sequence, offset) → which book is in which slot
│   ├── LayoutTracker     candidate elimination over all 1,765 layouts
│   ├── SearchGuide       which bookcase to search next while the layout is unknown (D-014)
│   ├── InventoryAdvice   when to read reward books, which potion to drink (D-016)
│   ├── Timing            measured tick-perfect action times, the defaults (D-017)
│   ├── nav/              collision grid, stairs/railings, Dijkstra distance fields
│   ├── solver/           route costs, Held-Karp, trip table, MDP solver
│   └── plan/             turns (player state + solved policy) into a concrete route
└── (plugin layer)        RuneLite glue: events, background service, overlays, config
    ├── FastArceuusLibraryPlugin
    ├── RouteService
    ├── RouteOverlay, RouteMinimapOverlay, RouteInfoOverlay
    ├── InventoryAdviceOverlay
    └── FastArceuusLibraryConfig
```

Only `src/main` ships. Code used only for research lives in `src/test`: the exact policy evaluator and
Monte Carlo simulator (`core/solver`), the offline tools (`tools/`), and `TimingLogPlugin`, a
developer-only companion plugin that `./gradlew run -Ptiming` loads to log tick-stamped moves, clicks and
messages for the timing tools (D-017, D-019).

`core` never touches the client. Everything in it can run in a unit test or the offline
`StrategyAnalysis` tool, so the optimiser is tested against the same code the plugin runs.

## Static data (shipped in `src/main/resources`)

| File | Contents | Source |
|---|---|---|
| `collision_25_59.bin` | Collision flags for region 25_59, planes 0-2 | Skretzo/shortest-path (BSD-2) |
| `transports.tsv` | Staircases and Agility railings with level requirements | Shortest Path + mejrs crowdsourced data, verified against object placements |

Bookcase coordinates and book sequences are compiled into `LibraryData` (from RuneLite's Kourend
Library plugin, BSD-2). See `THIRD_PARTY_NOTICES.md`.

## Runtime data flow

```
 game events ──► FastArceuusLibraryPlugin ──► LayoutTracker
 (client thread)        │                         │ solved layout
                        │ PlayerState             ▼
                        └──────────────► RouteService ──► fal-solver thread
                                              │             LibraryGraph (cached per movement settings)
                                              │             RouteCosts → TripTable → PolicySolver
                                              │             = Solution (once per layout + settings)
                                              │
                                              └─────────► fal-planner thread
                                                            Planner.plan(state) + path tracing
                                                            = Snapshot (volatile, immutable)
                                                                   │
 overlays (render thread) ◄────────────────────────────────────────┘
```

1. **Observation (client thread).** The plugin listens to menu clicks on bookshelves, the
   search animation, the item box that shows a found book, "nothing useful" chat, inventory
   changes, customer chat-head dialogue, NPC spawns, and the reshuffle chat message. It keeps
   a `LayoutTracker` and the player's state: tile, carried books, current request, the
   customer last helped, and where each customer is standing while the client shows them.
2. **Solve (background, once per layout).** When the tracker settles on a layout, or the
   movement settings change, `RouteService` cancels any running solve and starts a new one on the
   `fal-solver` thread. It builds the 15 × 15 + customer distance matrices from cached
   distance fields, then the trip table, then runs the average-cost MDP solver (about 3 s) on that one
   low-priority thread (D-019).
3. **Plan (background, per state change).** Every state change schedules a plan on the
   `fal-planner` thread. Requests are coalesced, so only the newest state is planned. The
   planner runs Held-Karp from the player's actual tile and scores each candidate trip using the
   solved values. Until the solve finishes it falls back to "collect everything missing".
   While the layout is still unknown it instead asks `SearchGuide` for the bookcase to search
   next (one forward Dijkstra from the player, then a pass over the candidate layouts) and plans
   a single "explore" stop. The result, including traced tile paths, is published as one
   immutable `Snapshot`. The paths are one walk (`Planner.walk`): each leg starts where the last
   ended, walked as the game walks it, to customers where they were last seen. When a customer
   moves, only the paths are redrawn on the same thread; the plan stays (D-024).
4. **Render.** Overlays read the latest `Snapshot`. They draw the path, numbered bookcase
   highlights, customer highlights, stair and railing labels, minimap dots, and the info panel.
   Nothing heavy runs on the client or render threads.
5. **Inventory hints (client thread, once a tick).** The plugin reads the inventory, run energy
   and the stamina varbit, and the distance to the next stop from an already-cached field.
   `InventoryAdvice` then decides whether to highlight reward books and which potion slot to box.

## Threads and safety

- Client-thread code reads game state and calls `RouteService.update(...)`, which only
  compares settings and submits tasks.
- Solver and planner tasks use immutable inputs (`Layout`, `RouteCosts`, `PlayerState`) and
  publish results through a `volatile` snapshot reference.
- A solve checks a cancellation flag between sweeps, so a reshuffle or settings change abandons
  stale work quickly.
- Executors are daemon threads and are shut down in `shutDown()`, which then drops the service.
  RuneLite keeps a disabled plugin, so nothing it solved stays in memory.

## Testing

| Test | Checks |
|---|---|
| `LibraryDataTest` | Slot count, sequences are permutations, duplicated bookcases, every layout places every book |
| `LayoutTrackerTest` | Convergence from random searches, what an empty search rules out, restart on contradiction |
| `SearchGuideTest` | Starting forecast, nearest-first on equal information, never re-suggesting a searched bookcase, finding every sampled layout from Villia |
| `InventoryAdviceTest` | Potion recognition, threshold, stamina-first, fewest doses, overflow, when to read reward books |
| `NavGraphTest` | Every bookcase reachable with one search tile, middle ring only via the top floor, railings one-way, walk = 2 × run |
| `HeldKarpTest` | Matches brute-force permutation search, reconstructed order achieves the cost, allowed-mask restriction |
| `PolicySolverTest` | Tight span bounds, zero-travel sanity case, optimal ≤ every baseline, exact evaluation and Monte Carlo agree |
| `PlannerTest` | Fetch plans match the solved policy, held request delivered immediately, searches keep the rest of the trip, the route and follow-up hold until the hand-in, last-helped customer skipped, heuristic fallback |
| `PluginLifecycleTest` | The plugin against a mocked client (RuneLite's own test setup): turning it off stops the solver and drops the route service, and turning it back on before the client thread catches up keeps the new one |
| `BehaviourTest` | Digests of the solved policy, the plans and walked paths for 300 seeded player states (with and without a solution) and a guided layout search, for three layouts and movement settings: any change to a route fails it until the expected lines are updated on purpose |

Offline tools in `src/test/java/.../tools/` (`MapDump`, `GeometryCheck`, `SolveBenchmark`,
`StrategyAnalysis`, `StrategyChart`, `XpChart`, `StateFactors`, `TimingSensitivity`, `AutopilotCompare`,
`SearchGuideCompare`) reuse `core` for research and to generate the reports in
[../analysis/](../analysis/) and the README charts. `TickTimings` and `PlaylogCheck` read a local
RuneLite log after a play session: the first measures action times from `TimingLogPlugin`'s lines, the
second compares a session with the model for the same requests.
