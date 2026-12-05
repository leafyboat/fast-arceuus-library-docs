# Strategy comparison (agility 99, 24 layouts)

Assumptions: tick-perfect play with the measured action times (`core/Timing`): running, every run rounded up to whole ticks, stairs 2 ticks, railing jump 6 ticks (+2 from the top floor), bookcase search 3 ticks, dialogue 3 ticks per book (constant, added to every strategy). Layouts sampled evenly from all 1765. Values are exact long-run averages under the model (`PolicyEvaluator`), not simulations.

| Strategy | Travel ticks/book (mean) | min | max | Books/hour (mean) | vs optimal |
|---|---|---|---|---|---|
| Optimal (this plugin) | 29.92 | 28.10 | 32.09 | 182 | +0.0% time |
| Optimal, no proactive laps | 30.24 | 28.45 | 32.37 | 181 | +1.1% time |
| Collect all missing when forced | 31.79 | 30.11 | 33.94 | 172 | +6.2% time |
| Grab nearby (detour <= 5 ticks) | 42.82 | 39.22 | 48.44 | 131 | +43.1% time |
| Naive (requested book only) | 51.60 | 47.13 | 54.80 | 110 | +72.4% time |

## How the optimal policy behaves

- Requests already in inventory: **76.2%**
- Forced trips: 23.8% of requests, collecting **1.53** extra books on average
- Proactive laps (after delivering, before asking): 10.7% of deliveries, 3.70 books per lap
- Mean books held when asking: 11.42

| Books missing after a delivery | Share of deliveries | Lap taken |
|---|---|---|
| 1 | 6.3% | 0.6% |
| 2 | 15.2% | 1.9% |
| 3 | 20.7% | 4.0% |
| 4 | 20.9% | 6.3% |
| 5 | 17.2% | 11.9% |
| 6 | 11.4% | 22.6% |
| 7 | 5.7% | 38.2% |
| 8 | 2.0% | 55.3% |
| 9 | 0.4% | 71.5% |
| 10 | 0.0% | 84.3% |
| 11 | 0.0% | 94.2% |
| 12 | 0.0% | 100.0% |

Mean solve time per layout: 1924 ms (8 threads).
