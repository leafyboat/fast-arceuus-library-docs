# Strategy comparison (agility 99, 24 layouts)

Assumptions: running, stairs 2 ticks, railing jump 3 ticks, bookcase search 2 ticks, dialogue 6 ticks per book (constant, added to every strategy). Layouts sampled evenly from all 1765. Values are exact long-run averages under the model (`PolicyEvaluator`), not simulations.

| Strategy | Travel ticks/book (mean) | min | max | Books/hour (mean) | vs optimal |
|---|---|---|---|---|---|
| Optimal (this plugin) | 27.94 | 26.26 | 29.99 | 177 | +0.0% time |
| Optimal, no proactive laps | 28.32 | 26.67 | 30.33 | 175 | +1.3% time |
| Collect all missing when forced | 29.80 | 28.20 | 31.85 | 168 | +6.7% time |
| Grab nearby (detour <= 5 ticks) | 39.66 | 36.63 | 45.00 | 131 | +42.0% time |
| Naive (requested book only) | 48.26 | 44.43 | 51.18 | 111 | +72.7% time |

## How the optimal policy behaves

- Requests already in inventory: **76.9%**
- Forced trips: 23.1% of requests, collecting **1.43** extra books on average
- Proactive laps (after delivering, before asking): 12.6% of deliveries, 3.48 books per lap
- Mean books held when asking: 11.53

| Books missing after a delivery | Share of deliveries | Lap taken |
|---|---|---|
| 1 | 6.2% | 0.8% |
| 2 | 15.6% | 2.4% |
| 3 | 21.5% | 5.1% |
| 4 | 21.6% | 8.6% |
| 5 | 17.3% | 16.0% |
| 6 | 10.9% | 28.2% |
| 7 | 5.0% | 43.6% |
| 8 | 1.6% | 59.8% |
| 9 | 0.3% | 74.7% |
| 10 | 0.0% | 86.8% |
| 11 | 0.0% | 100.0% |

Mean solve time per layout: 1935 ms (6 threads).
