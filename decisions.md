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

## D-008: Plan online from the player's tile, using the solved values as the scorer

The MDP assumes every trip starts at a customer, but in practice the player is often mid-route
when the state changes: a new request arrives while the player is upstairs, or the player strays.
The planner runs Held-Karp from the player's actual tile over the missing books and scores each
candidate set `P` by `travel(player → P → customer) + value(after delivery)`. The second term comes
from the solved `Solution`. That keeps the plan optimal under the model from any position, at a
cost of one 15-book Held-Karp (≈ 0.5 M operations) per state change.

## D-009: Show a heuristic route while the exact solve runs

Solving takes a couple of seconds after the layout is found. During that window the planner uses
"collect every missing book, then deliver" with a Held-Karp-optimal order, and the info box shows
"found, optimising...". The heuristic is only ~7% worse on average (see
[analysis](analysis/)), so the player loses little while waiting.

## D-010: Detect requests and deliveries from dialogue text, not from varbits

There's no game variable for the active request (varbits 4912-4915, `ZEAH_LIBRARY_*`, track quest
progress), so `RequestTracker` reads the customer chat-head dialogue:

- A request or reminder line names the book by its **full title** ("Speech of King Byrne I, on the
  occasion of his coronation."). Titles are matched as substrings of the tag-stripped text, ignoring
  case, line breaks and the final full stop. Short names like "Byrnes Coronation Speech" never appear
  in dialogue.
- Thank-you lines on delivery clear the request and record the last customer helped.
- "You're helping someone else" lines prove a request exists from one of the *other* customers.
- "Thanks for finding my book" lines rule that customer out.

A request can predate the plugin (made earlier or on another client). Until dialogue reveals it, the
request is **unknown**. The planner then shows no route and asks the player to talk to the
candidate customers, rather than wrongly sending them to a new one. The state is saved per RuneScape
profile, so a request survives logging out, and it's kept across world hops because a request belongs
to the player, not the world. Stale saved state corrects itself on the next contradicting line.
All of this is read-only and stays within [compliance.md](compliance.md).

## D-011: Agility railings depend on the player's real Agility level

Railing jumps are used only when the "Use railings" setting is on *and* the player's real Agility
level meets the requirement (52 middle floor, 62 top floor). Boosted levels are ignored, because
boosts can lapse mid-route. The level is bucketed (0/52/62) so a level-up between thresholds doesn't
trigger a re-solve.

## D-012: Draw paths the way the game walks them

Diagonal and straight steps take the same time, so there are usually many equally short paths. The
Dijkstra distance fields break ties arbitrarily, which drew zigzags the player would never walk.
Route *choice* still comes from the distance fields (which stairs or railing, and the total time is the
same), but every walking stretch is redrawn with the game's own route finder. That is a breadth-first
search trying west, east, south, north, south-west, south-east, north-west, north-east, keeping the
first way it reaches each tile and stopping at the first target it takes off the queue. In open space
this gives straight steps first and diagonals last (e.g. 5 east 2 north = E E E NE NE). The path to a
customer ends on whichever adjacent tile the game reaches first.

## D-013: Remember the layout per world, only while it's likely still current

Every client restart or relog used to forget the layout, so the player had to search for it again.
Layouts are per world and shuffle every 80-100 minutes, so a saved layout is only restored when it's
very likely unchanged (`LayoutMemory.judge`):

- **Certain:** the books-shifted message was seen on this world, and the layout was confirmed after
  it. The next shuffle can't come for 80 minutes from that message.
- **Likely:** no usable shuffle time, but a search found a book where the layout said within the last
  20 minutes. With shuffles every ~90 minutes it's still current at least ~80% of the time. The info
  box shows "remembered" until a search finds a book where expected.
- **Forget:** anything else, including 80-100 minutes after a seen shuffle unless recently confirmed.

A wrong restore costs one wasted trip, because the first contradicting search restarts tracking.
Stored in global config (not per account) for the eight most recent worlds. A new layout or a shuffle
is saved straight away. Re-confirmations (every found book) are saved at most once a minute, and
always on logout or hop, so a client crash costs at most a minute of trust.
