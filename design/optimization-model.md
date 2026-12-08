# Optimisation model

## Objective

Every delivered book earns the same reward (one Book of Arcane Knowledge), so the goal is to
**minimise long-run average time per delivered book**. That is an *average-cost Markov decision
process* (MDP). A finite-horizon "fastest next book" objective would be greedy and would never pay for
stockpiling.

The policy is solved for one layout and depends on the player's state (customer, books held, request,
position), not on an average over layouts. What it averages over is what the client can't show: the
next requests. Real sessions end, which the long-run objective ignores. Solved exactly for a session of
K books, the optimum that knows the end gains a fixed ~49 ticks (~1.5 books) at any length beyond about
20 books. All of it comes in the last books, where it stops stockpiling. See
[state-factors](../analysis/state-factors.md) and [decisions](../decisions.md) D-018 for this and the
other player-state factors.

## Why it's tractable

The problem looks NP-hard (it contains the travelling salesman problem), but the instance is tiny and fixed:

- **15 requestable books.** Held-Karp solves the shortest route through *every* subset of them exactly in
  2^15 × 15^2 ≈ 7M steps, a few milliseconds. No TSP heuristics are needed.
- **State:** (customer about to be asked, inventory) = 3 × 2^15 = 98,304 states. Position doesn't need
  to be in the state, because every stage starts and ends at a customer.
- **Action:** any subset of missing books (an exact Held-Karp route) plus the next customer. Searching
  every action of every state is a 3^15-sized subset enumeration per Bellman sweep (~300M cheap ops).
- A layout is fixed for 80-100 minutes, and solving one takes **about 3 s** on one thread (exact; convergence certified by
  span bounds).

### Why not pre-solve offline?

There are 1,765 layouts. The value table for one layout is 98,304 doubles; a full policy table
(customer × inventory × request → subset) is ~1.5M entries. Shipping every layout would mean hundreds
of MB to several GB, and solving them all takes about an hour of CPU. Solving on demand costs a few
seconds once per reshuffle, so the plugin does that instead. The layout-independent work *is* done
offline and shipped as data: collision map, staircase and railing transitions, bookcase search tiles.
See [decisions](../decisions.md) D-003.

## Definitions

- `S`: inventory, a 15-bit mask of requestable books held.
- `c`, `e`: customers (Villia, Gracklebone, Sam).
- `trip(c, e, P)`: fastest time from customer `c`, searching every book in `P` (best order, including
  search time), to customer `e`. `trip(c, e, ∅)` is the direct walk. All 9 tables × 2^15 entries come from
  three Held-Karp runs.
- Time unit: half-ticks (running = 1 per tile; stairs = 4; railing jump = 12, or 16 from the top floor;
  search = 6 by default, see `core/Timing`). Each run is rounded up to whole ticks (an even number of
  half-ticks) where it reaches a transport or a stop, since the player moves once per tick (D-017).

## Stage structure

1. Ask customer `c` for a request. `r` is uniform over the 15 books.
2. If `r ∈ S`, deliver immediately. Otherwise choose `P ⊆ ¬S` with `r ∈ P`, do `trip(c, c, P)`, then
   deliver. Inventory afterwards: `S0 = (S ∪ P) \ {r}`.
3. **Restock decision:** choose the next customer `e ≠ c` (the customer you just helped won't give
   another request straight away) and optionally books `P ⊆ ¬S0` to grab on the way: `trip(c, e, P)`.
   This is the "is a lap worth it now?" decision.

## Bellman equations

```
R(c, S0)    = min_{e≠c, P⊆¬S0}  trip(c, e, P) + h(e, S0 ∪ P)

h(c, S) + g = 1/15 Σ_r  { R(c, S \ r)                                          if r ∈ S
                        { min_{P⊆¬S, r∈P} trip(c, c, P) + R(c, (S ∪ P) \ r)      otherwise
```

`g` is the optimal average time per book. `h` holds relative values, normalised so that
`h(Villia, all books) = 0`.

## Solving

*Modified policy iteration* (`PolicySolver`):

1. **Improvement sweep:** exact enumeration of every action, recording the greedy choices
   (`restockChoice[c][S0]`, `forcedChoice[c][r][S]`).
2. **Evaluation sweeps** with the policy fixed. Each costs ~1.6M operations, about 1/200 of an improvement sweep.
3. Stop when `max(Th − h) − min(Th − h) < 1e-3` half-ticks. These two numbers bound the optimal gain
   from below and above, so the stopping rule certifies optimality.

Customers must alternate, so a policy can bounce between two of them and make the chain periodic.
The update therefore uses the *aperiodicity transform* `h ← (1−τ)h + τ(Th − Th(ref))`, τ = 0.7. It doesn't
change the optimal policy.

## Online decisions (in game)

The tables cover states where you're standing at a customer. In game you can be anywhere, so the
planner runs one Held-Karp from the player's actual tile over the missing books (milliseconds) and
combines it with the solved values:

- **Request active:** `min_P HK_player(P → c) + R(c, (S ∪ P) \ r)` over sets of missing books that
  include `r` if it's missing. If `r` is held, `P` can be empty: walk to `c` and deliver (D-023). If
  `c` asked for it in this conversation while it was held, the game hands it over there, so `P` is
  empty. The follow-up is the no-request plan below, made from the tile the walk to `c` ends on (the
  player's own tile in that conversation), so the plan after the hand-in is the same (D-024).
- **No request:** `min_{e≠last, P} HK_player(P → e) + h(e, S ∪ P)`

Re-planning happens whenever the inventory, request, or layout changes. By the principle of optimality,
the rest of an optimal plan stays optimal while you follow it.

## Modelling assumptions and their effect

| Assumption | Effect if wrong |
|---|---|
| Requests uniform over 15 books | Values shift; structure (stockpile, lap when many missing) is robust |
| Customer just helped can't be asked next | If false, the optimum can only improve (the model is conservative) |
| A bookcase is searched from one fixed tile | Every library bookcase has exactly one accessible side, so no error |
| Customers stand at their spawn tile | They wander within r = 3, a few tiles of error per visit. Decisions keep this assumption; paths and the predicted hand-in tile use where a customer is seen (D-024) |
| Constant search, stair and jump times | Measured tick-perfect values (D-017), all configurable. Dialogue time is constant per book (3 lines, a tick each), so it doesn't change the policy. Neither does search time: every book collected is delivered, so it's one search per book |
| Always running | Configurable; walking doubles step cost. Out of energy, every tile and standing tick costs the same fraction of its walking time, so the walking policy is optimal; the running policy is within 0.2% of it (D-018) |
| Play never stops | A session of known length gains ~1.5 books at its end (D-018) |
