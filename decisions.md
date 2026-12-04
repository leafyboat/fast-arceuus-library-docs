# Design decisions

Short ADR-style records. Newest at the bottom.

## D-001: Average time per book is the objective

Every delivery gives the same reward, so we minimise long-run average time per book (average-cost MDP)
rather than the time to the next book. Greedy "next book fastest" can't value stockpiling, and
stockpiling is the whole game.

## D-002: Solve the decision process exactly; no heuristics

The TSP component has at most 15 nodes, so Held-Karp over every subset is exact and takes milliseconds.
The MDP over (customer, inventory) has 98,304 states and can be solved exactly with full action
enumeration in a few seconds. Heuristic route builders (nearest neighbour, 2-opt) or rule-based laps
wouldn't save meaningful compute and would give up optimality.

## D-003: Solve per layout at runtime, not offline for all 1,765 layouts

- Offline pre-solving would need hundreds of MB to GB of tables, or a lossy compression of the
  policy, and still about an hour of CPU to produce.
- A layout lasts 80-100 minutes, and solving one takes ~2-3 s on a background thread.
- Layout-independent work *is* done offline and shipped as data: collision, stairs, railings, search
  tiles. Per-layout geometry (an 18 × 18 distance matrix) takes milliseconds.

The plugin solves in the background as soon as the layout is identified and shows the
"collect-all" heuristic route until the solve finishes.

## D-004: Re-derive the layout instead of reading RuneLite's Kourend Library plugin

Hub plugins can't access another plugin's internal state. We re-implement layout deduction as
candidate elimination over all 1,765 layouts, which is simpler to reason about than RuneLite's
incremental certainty scoring. Empty search results are tolerated when the slot holds Varlamore Envoy
or a book the player carries, and a contradiction with every candidate means the books moved, so
tracking restarts.

## D-005: Collision data from the Shortest Path plugin; stairs from crowdsourced movement

There's no RuneLite API to query collision for tiles outside the loaded scene, and the scene doesn't
always cover the whole library. We ship the 8 KB collision region `25_59` from Skretzo/shortest-path
(BSD-2). Its transport list is missing the **central-ring staircase** (1638-1639, 3810, 1) ↔
(1638-1639, 3803, 2), without which the middle-floor ring is unreachable. We rebuilt the stair table
from mejrs' crowdsourced movement data and verified it against object placements (ids 27851-27856).

## D-006: Distances in half-ticks

Running covers 2 tiles per tick. Using half-ticks as the unit keeps running steps (1), stairs (4),
railing jumps and searches as integers, so Held-Karp and the trip tables stay in `int`.

## D-007: Model a bookcase as one search tile

All 353 slots turned out to have exactly one walkable, unwalled cardinal neighbour. Distances to a
bookcase are distances to that tile, with no approximation.
