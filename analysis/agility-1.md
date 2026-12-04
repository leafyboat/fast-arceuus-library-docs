# Strategy comparison (agility 1, 24 layouts)

Assumptions: running, stairs 2 ticks, railing jump 3 ticks, bookcase search 2 ticks, dialogue 6 ticks per book (constant, added to every strategy). Layouts sampled evenly from all 1765. Values are exact long-run averages under the model (`PolicyEvaluator`), not simulations.

| Strategy | Travel ticks/book (mean) | min | max | Books/hour (mean) | vs optimal |
|---|---|---|---|---|---|
| Optimal (this plugin) | 30.44 | 27.67 | 32.97 | 165 | +0.0% time |
| Optimal, no proactive laps | 30.68 | 27.99 | 33.17 | 164 | +0.8% time |
| Collect all missing when forced | 32.27 | 29.61 | 34.76 | 157 | +6.0% time |
| Grab nearby (detour <= 5 ticks) | 45.20 | 39.32 | 53.04 | 117 | +48.5% time |
| Naive (requested book only) | 53.95 | 47.13 | 58.40 | 100 | +77.2% time |

## How the optimal policy behaves

- Requests already in inventory: **76.3%**
- Forced trips: 23.7% of requests, collecting **1.75** extra books on average
- Proactive laps (after delivering, before asking): 7.6% of deliveries, 4.63 books per lap
- Mean books held when asking: 11.45

| Books missing after a delivery | Share of deliveries | Lap taken |
|---|---|---|
| 1 | 9.5% | 0.4% |
| 2 | 16.5% | 1.4% |
| 3 | 19.1% | 2.6% |
| 4 | 18.5% | 3.6% |
| 5 | 15.6% | 6.6% |
| 6 | 11.1% | 13.2% |
| 7 | 6.4% | 28.6% |
| 8 | 2.6% | 49.6% |
| 9 | 0.6% | 71.7% |
| 10 | 0.1% | 87.5% |
| 11 | 0.0% | 94.7% |
| 12 | 0.0% | 100.0% |

Mean solve time per layout: 1977 ms (6 threads).
