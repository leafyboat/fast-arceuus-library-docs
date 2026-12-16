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

## D-014: Guide the layout search by information per tick

Before the layout is known, the plugin used to shade bookcases by their chance of holding a book and
left the order to the player. Now it also picks the next bookcase and draws the path to it
(`SearchGuide`). Every remaining candidate layout predicts what a search would show: a particular book
or nothing. The guide scores each unsearched bookcase by the information its result carries (the
entropy of those predictions, in bits) divided by the half-ticks to walk there and search it, and takes
the best.

Measured with `tools/SearchGuideCompare` over 253 layouts and 11 starting points (the three customers
and bookcases on every floor), running at Agility 99 with the measured action times (D-017: 3-tick
searches, runs in whole ticks; the first comparison used 2-tick searches and gave 59 ticks for the
chosen rule, with the same ranking). Time is until the layout is known:

| Rule | Mean | p90 | Searches | First book found after |
|---|---|---|---|---|
| Information per tick (chosen) | 79 ticks (47 s) | 126 | 14.0 | 61 ticks |
| Chance of a book per tick | 83 ticks | 132 | 14.2 | 61 ticks |
| Nearest bookcase that might hold a book | 84 ticks | 139 | 15.6 | 65 ticks |
| Sweep in bookcase index order | 94 ticks | 137 | 14.2 | 76 ticks |
| Information per tick, plus a rollout of the best 6 once ≤ 40 layouts remain | 78 ticks | 125 | 14.0 | 61 ticks |

Finding the first book takes most of the time, and there every rule except the index sweep does about
the same, because they all go for nearby bookcases with a fresh chance. The gain comes after the first
find, when about five layouts remain: the information rule goes for the nearest bookcase that tells
them apart rather than the likeliest one. The index sweep wastes walking: neighbouring indices are
often on the far side of a wall. The rollout gains half a tick, which doesn't justify the extra
complexity.

The guide re-picks after every search result, from where the player is standing. It doesn't re-pick
while the player walks, so the target doesn't jump around.

## D-015: A held book still shows up when its bookcase is searched

The tracker used to treat an empty search as possibly "a book you're already holding", so empty
results at those bookcases ruled nothing out. A play-session log settles it: searching shows
*"You find: A letter from Lord Hosidius to the Council of Elders. You already have a copy."* RuneLite's
Kourend Library plugin also resets on any unexpected empty except Varlamore Envoy. So an empty result
now rules out every layout with a requestable book in that bookcase. Varlamore Envoy keeps its
exception, because it only shows up for players who have started its quest. The log shows it
for a player who has.

This matters most after a reshuffle mid-session, when the player is holding ten or more books. Under
the old rule, finding the layout from scratch while carrying 11 books took about 4 times as long in
simulation (~240 ticks against ~59).

## D-016: Inventory hints: read reward books on fetch trips, drink at a threshold

Two hints, both drawn as an outline around inventory items (`InventoryAdvice`, `InventoryAdviceOverlay`).
The outline traces the item's sprite, the way Inventory Tags does. The first version drew a filled
square: item sprites aren't centred in their slot, so the square looked misplaced, and the fill tinted
the potion until it looked like a different item.

- **Reward books.** Reading a Book of Arcane Knowledge takes about two ticks (a session log shows
  reads a second apart) and doesn't stop the player running, so reading on the way somewhere costs
  nothing. It does hold back a bookcase search until the reading stops (measured 2026-12-04, see
  game-mechanics.md). Turning the highlight off a couple of ticks before each bookcase was considered
  and rejected: a highlight that switches on and off mid-trip is more confusing than the
  few ticks it would save. What matters is that quick back-to-back turn-ins never light it up, and a
  lap does. The books are highlighted for a whole **fetch trip**: from when the route has a bookcase to
  search for a book until the player next talks to a customer. Short hops between customers don't
  count. They're also highlighted, with an info-box line, when the free inventory slots are fewer than
  the books the route still picks up. Each book is a separate unstackable item, so unread rewards
  would otherwise block the route.
- **Energy potions.** Nothing until run energy drops below a threshold (default 30%). Drinking later
  never wastes a dose, as long as the player doesn't run out, and staying near full energy wastes
  natural regeneration. Then a stamina potion if its effect isn't running (`VarbitID.STAMINA_ACTIVE`),
  otherwise the biggest restore that won't overflow 100%: super energy (20%), then energy (15%), then
  stamina. A second stamina dose only resets the 2-minute timer. Within a kind, the item with the
  fewest doses is picked, to free a slot sooner. Barbarian mixes count as their potion.
  Once a potion is highlighted it stays highlighted until it's drunk: the item in that slot changes, or
  energy rises 10 points (a dose from elsewhere, or a long rest).

The first version blinked. Its potion highlight followed the threshold directly, and energy drains
while running and regenerates while searching, so it crossed back and forth. Its reward-book highlight
followed "moving, and at least 8 tiles from the next stop", which changed from tick to tick. The rule from
testing: once it's green, it stays green until it's clicked.

Both hints are config options under **Inventory**, along with the threshold and the colour.

## D-017: The books/hour figure is a tick-perfect ceiling built on measured action times

The plugin shows a "max books/hour" and the analysis compares strategies by it, so the figure has to
mean one consistent thing. It now means: the long-run rate of the optimal policy for this layout if
every action is played tick-perfectly, meaning each click lands on the tick its result shows. It
leaves out reaction time, the same for every strategy, so comparisons between strategies stay fair.

The action times behind it were guesses (search 2, stairs 2, railing 3, dialogue 6 ticks). They're
now measured from the plugin's tick-stamped timing log (see game-mechanics.md, "Action timings") and
live in `core/Timing`: search **3**, stairs **2**, railing jump **6** plus **2** from the top floor,
dialogue **3** per book. Two model changes came with them:

- **Runs end on whole ticks.** Running covers 2 tiles per tick, so the half-tick unit (D-006) let an
  odd run finish half way through a tick. Every run is now rounded up to whole ticks where it reaches a
  transport (inside the search) and where it reaches its stop (`DistanceField`, `distancesFrom`).
  Rounding up never reorders two times, so Dijkstra stays exact.
- **A railing jump's cost depends on the floors it drops.** The top-floor jump passes through the
  middle floor and takes 2 ticks more.

Averaged over 24 layouts at Agility 99 the ceiling went from 177 to 182 books/hour: searches cost a
tick more, dialogue three ticks less. `tools/TimingSensitivity` shows what each assumption is worth:
a search tick about 6 books/hour, a dialogue tick 5, the railing time 1-2 per extra 3 ticks.

**Known limit.** Customers wander, but the model sends the player to one fixed tile per customer. Legs
to and from a customer can be a few ticks longer or shorter than modelled.

## D-018: One long-run policy per layout; session length, run energy and action speed stay out

The question was whether a policy that minimises the long-run time per book suits a session of an hour,
and which other parts of the player's state the client can show should feed the solve. The solve
already depends on the layout, the books held, the request, the customer, the player's tile and the
Agility level. `tools/StateFactors` checks the rest the same way: solve with the factor, then play the
policy that ignores it under the same conditions
([state-factors](analysis/state-factors.md), 24 layouts at Agility 99).

- **Session length.** The exact optimum for a session of exactly K books, found by backward induction,
  beats the plugin's policy by a fixed ~49 ticks (~1.5 books) at any length beyond about 20 books.
  That's 0.8% of an hour. All of it comes in the last books, where knowing the end means no longer
  stockpiling: it finishes holding ~7 books instead of ~11. The client can't show when the player will
  stop, and an "end of session" setting isn't worth the extra input.
- **Agility.** Already modelled (D-011). Following the Agility 99 policy without railings costs 2.6%;
  Agility 52 against 62 costs 0.1%. Above 62 nothing changes in the model.
- **Run energy and potions.** Without a stamina effect, the policy drains about 7% energy per book at
  Agility 99 and 0 kg, so a full bar lasts ~14 books. Once energy runs out, regeneration limits running,
  and every tile and standing tick then costs the same fraction of its walking time. So the walking
  policy is optimal, and the running policy is within 0.2% of it (at most 0.35%). Energy sets the speed,
  147-153 books/hour against 182, not the route. It stays out of the solve; the potion hint (D-016) is
  what helps.
- **Search or reaction time per bookcase.** No effect on the policy. Every book collected is delivered,
  so search time is a fixed cost per book, like dialogue. 4- and 5-tick searches give the same policy.
- **Not measured.** Free inventory slots: the policy holds 14 or more books at 11% of requests, which
  matters only in a crowded inventory, and the reward-book hint covers it. Where the customer is
  standing right now: the model uses the spawn tile (D-017, known limit). Time to the next reshuffle:
  held books carry over to the new layout.

Averaging stays only over what the client can't show: the next requests and where customers will
wander.

## D-019: Ship only what players use; credit what we reused

Preparing the Plugin Hub submission. With `build=standard` the Hub compiles only `src/main`, and its
review checks security and rule compliance, so everything in `src/main` should be code a player runs.

- **Research code moved to `src/test`.** The exact policy evaluator and the Monte Carlo simulator are
  used only by tests and tools. The tick-stamped timing log is now `TimingLogPlugin`, a developer-only
  plugin that `./gradlew run -Ptiming` loads next to this one, so `tools/TickTimings` still works and no player
  installs a click and chat logger. Members used by nothing were removed. `src/main` went from 6,508 to
  about 5,700 lines.
- **One solver thread.** Two threads cut a solve from about 3.2 s to 2.6 s. The solve runs in the
  background once per layout, so that isn't worth a thread pool, a "Solver threads" setting that forces
  a re-solve, and the `Thread.interrupt` call the Hub's rules flag. `tools/StrategyAnalysis` and
  `tools/StateFactors` still run layouts in parallel.
- **No timing settings.** The search, stair, railing and dialogue ticks are measured constants (D-017),
  not preferences, so they're no longer settings. "Use railing shortcuts" and "Assume running" stay,
  under Movement. Old values of the removed keys are simply ignored.
- **Credits.** Files with code or data from RuneLite's Kourend Library plugin keep Abex's original
  BSD 2-Clause header. `THIRD_PARTY_NOTICES.md` lists every source with its licence text, and the README
  thanks RuneLite, Shortest Path, mejrs/data_osrs and Library Autopilot (two ideas, no code). `LICENSE`
  is the Plugin Hub's text with our name, as reviewers ask.
- **Claims.** The README says "optimal under the model" rather than "provably optimal", and the
  comparison with Library Autopilot's routing, which comes from our model of its code, stays in
  research/library-autopilot.md rather than the README.

The steps that remain are in [release.md](release.md).

## D-020: Turn Kourend Library off while this plugin is on

RuneLite's Kourend Library plugin is on by default, and the two draw over each other in the library:
two tiles on every bookcase while searching, the same book names twice on searched bookcases, two
markers on the customer and two boxes in the top left. Its hint arrow points at the requested book
even when the route goes somewhere else first.

The plugin declares `conflicts = {"Kourend Library"}`. RuneLite's plugin manager then keeps the two
exclusive: starting this plugin switches Kourend Library off, and switching Kourend Library on switches
this plugin off. 117 HD (GPU), Corner Tile Indicators (Tile Indicators) and Loot Filters (Ground
Items) do the same with built-in plugins. Conflicts match by name, so a test checks it against
RuneLite's current name for the plugin.

- **Not chosen: running side by side.** Detecting Kourend Library and dropping our duplicate labels
  would leave its tiles, icon grids, tutorial box and hint arrow, which are most of the clutter, and
  we would have to follow its drawing as it changes.
- **What players lose** while this plugin is on: Kourend Library's sidebar list of book locations, its
  item icons, its customer marker shown at all times, its Varlamore Envoy marker during The Depths of
  Despair and its manual reset. *Label all books* covers locations in the game world. Feature parity is
  tracked in [issue #1](https://github.com/leafyboat/fast-arceuus-library/issues/1).
- **Uninstalling** this plugin leaves Kourend Library off until the player switches it back on, as with
  117 HD and GPU. The README says so.
- **Stale hint arrow.** Kourend Library doesn't clear its hint arrow when it stops, so switching plugins
  mid-request may leave one on screen until something else clears it. Not handled yet (issue #1).

## D-021: Docs live in their own repository

The Plugin Hub labels each update PR by the lines changed, in every file, between the old and the new
pinned commit (`runelite-github-app`): `size-xs` up to 25, `size-s` up to 250, `size-m` up to 1,000,
`size-l` up to 4,000. The labels were added "for easier at-a-glance prioritization" of reviews; nothing
is gated on them. Docs made up most of our updates (1.0.2: 97 lines, 71 of them docs and 5 of shipped
code), so writing them felt costly.

The docs moved, with their history, to
[fast-arceuus-library-docs](https://github.com/leafyboat/fast-arceuus-library-docs) in 1.0.3. The plugin
repository ignores `docs/`, and developers clone the docs repository there, so every path in the code,
the tools and CLAUDE.md still works. The README links here and loads its charts from here.

- **Not chosen: a submodule.** A submodule bump counts as 2 lines and the Hub's packager never fetches
  submodules (a plain `git clone` and `git checkout`), so it would work too. But none of 400 sampled
  Hub plugins has one, and it would stand out in review for nothing the ignored clone doesn't give.
- **Not chosen: the GitHub wiki.** It has no API for pages, and wiki changes can't go through pull
  requests.
- **Cost.** Removing `docs/` made 1.0.3 a `size-l` update, once. Docs no longer share a commit with the
  code they describe: a docs change goes straight to this repository's `main` alongside its code PR.

## D-022: No world-hop advice: whether a hop pays depends on the player

[Issue #6](https://github.com/leafyboat/fast-arceuus-library/issues/6) asked whether the plugin should
tell the player to hop worlds when the layout is slow. A hop gives a random layout, and held books and
the request carry over (D-010), so leaving a slow layout can gain more books than finding the new one
costs. A build was started, with a red "Hop worlds" tile under the player in place of the route and a
setting to turn it off, and dropped before merging.

**The best rule for tick-perfect play** ([world-hop](analysis/world-hop.md)) treats the hop as an
optimal-stopping decision on the layout's rate once it's found, solved over all 1,765 layouts, with
another hop allowed when the new layout is slow too. At Agility 62+ it leaves layouts below about 181
books/hour (182 just after a seen shift), 35% of them. Each hop gains 2.3 books on average, and the
long-run rate rises by 0.95% (1.7 books/hour). Without railings layouts differ more: 2.4% (4.1
books/hour).

**Why not.** Everything else the plugin shows is best for every player. Hesitating adds the same ticks
to every book, so the best route doesn't depend on speed, and not knowing when the player will stop
costs about 1.5 books a session (D-018). A hop depends on both:

- **Pace.** For a player slower than tick-perfect the gap between layouts shrinks in books/hour while
  the layout search grows. Following the tick-perfect rule gains 0.65% at 0.6 s per action, 0.35% at
  1.2 s, nothing at 1.8 s, and loses books beyond that (−0.46% at 3 s). The plugin could estimate pace
  from the session rate, and a rule re-solved for each pace never loses, but it gains only 0.1-0.7%.
- **Session length**, which the client can't show. The hop and the search cost about 3 books up front.
  From a 10th-percentile layout a hop pays only after 26 more minutes of play (37 at 1.2 s per action);
  stopping sooner loses books.

So no single rule is right for every player, and the best case is about 1% for players with railings.
A cue that replaces the route would be the first one that can cost books.

- **The hop itself** isn't measured. The OSRS Wiki documents only the 12-second lock after combat,
  which doesn't apply in the library. From 5 to 30 s the tick-perfect gain goes from 1.1% to 0.7%.
- **If revisited:** a rule that waits for the session rate and uses the threshold for that pace, or
  the layout's rank in the info box ("slower than 90% of layouts") with no advice.

## D-023: Plan a request the same way whether or not its book is held

The planner had a fixed rule for an active request whose book is already held: walk straight to the
customer. That's right in the conversation where the customer asks, because the game hands the book
over there. But a trip often picks up the requested book before other books it set out to carry, and
the rule then dropped the rest of the trip, which came back as a lap after the hand-in. The route the
player was following changed under them, and the solved policy wasn't followed.

**Now** an active request is always planned as `min_P HK_player(P → c) + R(c, (S ∪ P) \ r)` over sets
of missing books that include `r` if it's missing. If `r` is held, `P` can be empty: walk straight to
the customer. By the principle of optimality, the re-plan after each pickup keeps the rest of the trip.
Sets are tried in increasing order, so a tie is broken the same way before and after each pickup, and
goes to delivering now if the book is held. Decisions come from the solved values in every state; the
only fixed behaviour left is what the game forces (D-002, D-008).

[Route stability](analysis/route-stability.md), 24 layouts × 1,000 books, Agility 62+:

- **1.0.3.** The rest of the route changed after 12.2% of searches, every time because of this rule
  (12.3 times per 100 books). Walking straight to the customer there cost 1.48 half-ticks per book,
  2.25% of the books/hour; 1.96% with customers wandering.
- **Now.** No route changed after any of 24,274 searches. The books/hour ceilings don't change: they
  come from the solver, which always planned whole trips.
- **Known limit.** The model treats the four tiles around a customer as one spot, so when a customer
  asks for a book the player holds, the plan can show a trip for the two lines of the conversation
  that hands the book over anyway: 10 of 18,041 such requests, 157 of 18,330 with customers wandering
  up to 3 tiles. The next step shown after the hand-in changes about as often as for other hand-ins.
- **Not changed.** The next step shown before a hand-in is the solver's choice for the spot next to
  the customer, and the plan after the hand-in comes from the player's real tile, so it changes at the
  hand-in in 11-13% of hand-ins (about 23% with customers wandering).

## D-024: Plan the next step from where the walk to the customer ends

While a request is active the plugin shows the route to the customer and, after it, the next step.
That next step was the solver's choice for the spot next to the customer (its four tiles taken as one),
but the plan after the hand-in comes from the player's real tile. The choices there are near-ties: when
the policy laps before asking, the lap wins by under a tick in 48% of cases and under two in 79%
(mean 1.32 ticks, 24 layouts × 10,000 hand-ins). A tile's difference flipped the next step at 11-13% of
hand-ins, about 23% with customers wandering (D-023).

**Now** the next step shown is the same calculation as the plan after the hand-in, on the same input:

- It's planned by the same planner code, from the tile the drawn walk to the customer ends on: next to
  where the customer was seen when the route was planned, or their spawn point if they weren't in view.
- When a customer asks for a book the player holds, the game hands it over in that conversation, so
  the plan is the hand-in alone and the next step is planned from the player's own tile. The
  conversation sets this, not the player's position. This removes D-023's known limit.
- Decisions still assume customers stand on their spawn point (the solved values and the planner's
  costs). Only the paths and the predicted hand-in tile use where a customer is seen.
- The path to a customer goes to where they stand. When they move, the paths are redrawn and nothing
  is re-planned; the next step's line starts where that leg ends. Paths are drawn as one walk, each leg
  starting where the last one ended.

[Route stability](analysis/route-stability.md), 24 layouts × 1,000 books, Agility 62+:

- **Customers on their spawn point, or seen and staying put until the hand-in.** No route or next step
  changed after any search, and the next step shown changed at no hand-in.
- **Customers moving after the route was planned**, to a random tile within 3 of their spawn point
  (their documented wander range) at every conversation, unseen by the planner: the next step changed
  at 25.4% of hand-ins after a trip and none for a held book, 6.0% of all hand-ins. This is the known
  limit: the next step comes from where the customer stood when the route was planned. In game the
  planner sees them anew at every plan, so this is an upper bound.
- The books/hour ceilings don't change: they come from the solver.

**Cost.** The same plans as before, plus one planner call for the next step in each plan with an
active request: 0.06 ms typically, about 5.5 ms at worst. A customer moving costs a path search
(0.08 ms) and no plan.

**Rejected.**

- **Keeping the next step shown until the hand-in**, then following it. A rule on top of the policy,
  and it costs 0.18% of the time per book with customers on their spawn point, 0.93% with them
  wandering.
- **Planning every step as if the customer stood on their spawn point.** Stable, but with customers
  wandering it chooses differently from a plan from the real tile in 21% of plans made at a customer,
  costing 1.11% of the time per book.
- **Re-planning when a customer moves.** More plans, and the route shown would change while the
  customer wanders, which is what this decision is meant to stop.

## D-025: Tests pin behaviour, so changes to it are deliberate

Checking every change in game doesn't scale, and the unit tests checked properties of the solver and
planner (optimal against baselines, consistent with the policy) but not their exact output. A
performance change that altered a route, such as one tie broken the other way, would have passed.

**Now** `BehaviourTest` pins what the plugin decides, for three layouts and movement settings (running
with both railings, running with the low railing only, walking without railings):

- the gain, and a digest of the solved policy's choice in every state;
- digests of the plan and walked paths for 300 seeded player states, with and without a solution,
  covering every request situation, customers seen or not, and a player outside the library;
- a digest of a guided layout search from Gracklebone until the layout is known.

A change that should keep behaviour passes it untouched. One meant to alter routes updates the expected
lines, and the pull request says what changed and why. The failure message shows which part moved. The
plugin's RuneLite side is tested the same way against a mocked client, set up like RuneLite's own
plugin tests (`PluginLifecycleTest`), rather than by hand in game. In-game checks remain for game facts
a mock can't know: widget ids, chat text, event order.

**Cost.** About 11 s more per test run (three solves), and an update of three lines when routes are
meant to change.

**Rejected.**

- **A readable snapshot file of every plan.** Reviewable diffs, but hundreds of lines in the repository,
  and every line lands in the next Hub update's diff.
- **Only property tests.** They allow any of several equally valid routes, so they can't tell an
  intended change from an accidental one.

## D-026: Rules are checks, not prose

Rules written in CLAUDE.md and these docs hold only while whoever reads them, a person or an agent,
remembers them. "All tests must pass before committing" was one, and D-025's pinned behaviour leans on
it.

**Now** the tests are enforced before a commit and before a merge:

- A GitHub Actions workflow (`.github/workflows/test.yml`) runs `./gradlew test` on every pull request
  into `main` and every push to it. Its actions are pinned by commit, and the repository allows only
  those three actions, pinned.
- A ruleset on `main` requires that run, named `test`, to pass, with no bypass, the owner included.
  Every change, README and CLAUDE.md too, reaches `main` through a pull request whose branch is up to
  date with `main`.
- A git hook in the repository (`.githooks/pre-commit`) runs the same checks before a commit while code
  or build files have changes, and stops the commit if they fail. It works for any person or agent using
  git, once a clone sets `git config core.hooksPath .githooks`. It can be skipped with `--no-verify` and
  tests the working tree, so the CI run is the gate that counts; the hook reports a failure sooner.

A new rule that a program can check goes in as a check: a test for what the code must do, the hook,
workflow or ruleset for how changes land. Prose is for the judgement calls a program can't make.

**Cost.** The workflow, the hook and the CLAUDE.md lines are in the next Hub update's diff. A commit
with code changes waits for a test run. A README fix needs a pull request.

**Rejected.**

- **A Claude Code hook as the commit gate.** The first version used one, but only Claude agents run it.
  The git hook runs for anyone using git, and GitHub enforces the rules for everyone.
- **Letting the owner bypass the check.** An agent working with the owner's login could then merge past
  a failing run, which is what this decision exists to stop.

## D-027: No new comments in Java code

Comments drift from the code they describe, and most restate it. The code is the source of truth. The
old rule, no comments that restate code, left the call to whoever wrote one.

**Now** a change may not add comments to Java code, in `src/main` or `src/test`. `CommentCheck` (a tool
in `src/test`) reads every Java file in the working tree and in a base commit and lists the comments the
base doesn't have. A comment moved with its code matches; an edited one counts as new, so a stale comment
is deleted rather than reworded. Licence headers on copied files, which the Plugin Hub requires, are
allowed (they contain "Copyright"). Comments already in the code stay.

It runs in CI on every pull request against the base branch, failing the `test` check, and in the git
pre-commit hook against `HEAD` (D-026). A small lexer finds the comments, so `//` in a string such as a
URL doesn't count, and `CommentCheckTest` checks that.

**Cost.** The tool and its test, in the next Hub update's diff. What a comment would have said has to be
said by a name, a smaller method or a test, or in these docs.

**Rejected.**

- **Checkstyle or PMD.** They add plugins and configuration to `build.gradle`, and would flag every
  existing comment or need a baseline of them.
- **A pattern over the diff's added lines.** It reads `//` in a string as a comment and can't tell a moved
  comment from a new one.
- **Removing every existing comment now.** Hundreds of changed lines in the next Hub diff with no change
  in behaviour.
