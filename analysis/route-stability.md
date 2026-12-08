# Route stability

How often a re-plan changes the route the plugin showed a moment before, from
[RouteStability.java](RouteStability.java): the planner's own advice played for 1,000 books on each of
24 layouts, uniform random requests, running, Agility 62+, measured action times. Customers:

- **Spawn point:** they stand on their spawn point.
- **Moved, unseen:** at every conversation each is put on a random walkable tile within 3 of their
  spawn point, their documented wander range, and the planner assumes the spawn point. This is a
  customer who moves after the route was planned.
- **Moved, seen:** the same, but the planner sees where they stand. This is a customer who stays put
  until the hand-in.

## D-024

| | Spawn point | Moved, unseen | Moved, seen |
|---|---|---|---|
| Searches | 24,280 | 24,257 | 24,257 |
| ...rest of the route changed | 0 | 0 | 0 |
| ...next step shown changed | 0 | 0 | 0 |
| Requests for a book already held | 18,022 | 18,373 | 18,373 |
| ...next step shown changed at the hand-in | 0 | 0 | 0 |
| Hand-ins after a trip | 5,978 | 5,627 | 5,627 |
| ...next step shown changed at the hand-in | 0 | 1,429 (25.4%) | 0 |
| All hand-ins: next step shown changed | 0 | 6.0% | 0 |

The next step shown is planned by the same planner code as the plan after the hand-in, from the tile
the drawn walk to the customer ends on, so the two match unless the customer moves after the route was
planned. With customers moved unseen, the walk ends next to the customer but the next step was planned
from next to their spawn point: the upper bound of D-024's known limit. A request for a book already
held is handed over in that conversation, and its next step is planned from the player's own tile, so
it never changes.

## Before D-024

From the tool's earlier version (docs commit 389db63), whose "wandering" customers moved like "moved,
unseen" above. 1.0.3 is the planner before D-023.

### After a search

| | 1.0.3, spawn point | 1.0.3, wandering | D-023, spawn point | D-023, wandering |
|---|---|---|---|---|
| Searches | 24,273 | 24,252 | 24,274 | 24,264 |
| Rest of the route changed | 2,955 (12.2%) | 2,602 (10.7%) | 0 | 0 |
| Requested book picked up with more searches planned after it, per 100 books | 12.3 | 10.8 | 10.0 | 9.3 |
| Cost of walking straight to the customer there, half-ticks per book | 1.48 (2.25%) | 1.29 (1.96%) | (1.12) | (1.08) |

In 1.0.3 every change after a search was the requested book picked up mid-trip: the planner walked
straight to the customer and dropped the rest of the trip, at the cost in the last row (percent of the
time per book, dialogue included). With D-023 that cost is only what the old rule would have lost.

### At a hand-in

| | 1.0.3, spawn point | 1.0.3, wandering | D-023, spawn point | D-023, wandering |
|---|---|---|---|---|
| Requests for a book already held | 17,565 | 18,071 | 18,041 | 18,330 |
| ...where the plan shows a trip before the hand-in | 0 | 0 | 10 | 157 |
| ...next step shown changed at the hand-in, those | | | 0 | 44 (28%) |
| ...next step shown changed at the hand-in, the rest | 2,167 (12.3%) | 4,278 (23.7%) | 2,301 (12.8%) | 4,221 (23.2%) |
| Hand-ins after a trip | 6,435 | 5,929 | 5,959 | 5,670 |
| ...next step shown changed at the hand-in | 693 (10.8%) | 1,421 (24.0%) | 658 (11.0%) | 1,364 (24.1%) |
| ...same, planned from where the walk ends | 0 | 1,365 (23.0%) | 0 | 1,286 (22.7%) |

With D-023 the plan could show a trip for the two lines of the conversation that hands a held book
over (the model treats the four tiles around a customer as one spot, so leaving and coming back could
look up to a tick better). The next step shown before a hand-in was the solver's choice for that spot,
and the planner re-plans from the player's real tile after the hand-in, so the next step changed in
11-13% of hand-ins with customers on their spawn point and about 23% with them wandering. D-024 plans
it from where the walk ends and hands a held book over in the conversation.
