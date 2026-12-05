# Strategy comparison (agility 1, 24 layouts)

Assumptions: tick-perfect play with the measured action times (`core/Timing`): running, every run rounded up to whole ticks, stairs 2 ticks, railing jump 6 ticks (+2 from the top floor), bookcase search 3 ticks, dialogue 3 ticks per book (constant, added to every strategy). Layouts sampled evenly from all 1765. Values are exact long-run averages under the model (`PolicyEvaluator`), not simulations.

| Strategy | Travel ticks/book (mean) | min | max | Books/hour (mean) | vs optimal |
|---|---|---|---|---|---|
| Optimal (this plugin) | 31.96 | 29.21 | 34.57 | 172 | +0.0% time |
| Optimal, no proactive laps | 32.18 | 29.51 | 34.75 | 171 | +0.7% time |
| Collect all missing when forced | 33.77 | 31.15 | 36.31 | 163 | +5.6% time |
| Grab nearby (detour <= 5 ticks) | 47.26 | 41.19 | 54.89 | 119 | +47.9% time |
| Naive (requested book only) | 56.19 | 49.13 | 60.87 | 101 | +75.8% time |

## How the optimal policy behaves

- Requests already in inventory: **76.1%**
- Forced trips: 23.9% of requests, collecting **1.78** extra books on average
- Proactive laps (after delivering, before asking): 6.9% of deliveries, 4.82 books per lap
- Mean books held when asking: 11.41

| Books missing after a delivery | Share of deliveries | Lap taken |
|---|---|---|
| 1 | 9.5% | 0.3% |
| 2 | 16.5% | 1.2% |
| 3 | 18.9% | 2.2% |
| 4 | 18.3% | 3.0% |
| 5 | 15.5% | 5.6% |
| 6 | 11.2% | 11.7% |
| 7 | 6.5% | 26.5% |
| 8 | 2.7% | 47.4% |
| 9 | 0.7% | 69.4% |
| 10 | 0.1% | 86.8% |
| 11 | 0.0% | 90.6% |
| 12 | 0.0% | 100.0% |

Mean solve time per layout: 1933 ms (8 threads).
