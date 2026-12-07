# Route stability

How often a re-plan changes the route the plugin showed a moment before, from
[RouteStability.java](RouteStability.java): the planner's own advice played for 1,000 books on each of
24 layouts, uniform random requests, running, Agility 62+, measured action times. "Wandering" puts the
customer on a random walkable tile within 3 of its spawn point at each visit, which is more than they
move in game (a few tiles, in their corner of the ground-floor hall). 1.0.3 is the planner before D-023.

## After a search

| | 1.0.3, spawn point | 1.0.3, wandering | D-023, spawn point | D-023, wandering |
|---|---|---|---|---|
| Searches | 24,273 | 24,252 | 24,274 | 24,264 |
| Rest of the route changed | 2,955 (12.2%) | 2,602 (10.7%) | 0 | 0 |
| Requested book picked up with more searches planned after it, per 100 books | 12.3 | 10.8 | 10.0 | 9.3 |
| Cost of walking straight to the customer there, half-ticks per book | 1.48 (2.25%) | 1.29 (1.96%) | (1.12) | (1.08) |

In 1.0.3 every change after a search was the requested book picked up mid-trip: the planner walked
straight to the customer and dropped the rest of the trip, at the cost in the last row (percent of the
time per book, dialogue included). With D-023 that cost is only what the old rule would have lost.

## At a hand-in

| | 1.0.3, spawn point | 1.0.3, wandering | D-023, spawn point | D-023, wandering |
|---|---|---|---|---|
| Requests for a book already held | 17,565 | 18,071 | 18,041 | 18,330 |
| ...where the plan shows a trip before the hand-in | 0 | 0 | 10 | 157 |
| ...next step shown changed at the hand-in, those | | | 0 | 44 (28%) |
| ...next step shown changed at the hand-in, the rest | 2,167 (12.3%) | 4,278 (23.7%) | 2,301 (12.8%) | 4,221 (23.2%) |
| Hand-ins after a trip | 6,435 | 5,929 | 5,959 | 5,670 |
| ...next step shown changed at the hand-in | 693 (10.8%) | 1,421 (24.0%) | 658 (11.0%) | 1,364 (24.1%) |
| ...same, planned from where the walk ends | 0 | 1,365 (23.0%) | 0 | 1,286 (22.7%) |

When a customer asks for a book you hold, the game hands it over in that conversation. With D-023 the
plan can show a trip for those two lines (the model treats the four tiles around a customer as one
spot, so leaving and coming back can look up to a tick better). The next step shown after the
hand-in then changes about as often as for other hand-ins.

The next step shown before a hand-in is the solver's choice for the spot next to the customer. After
the hand-in the planner re-plans from the player's real tile, so the next step changes in 11-13% of
hand-ins with customers on their spawn point and about 23% with them wandering. Planning that step
from where the walk ends removes the first, not the second. Not changed yet.
