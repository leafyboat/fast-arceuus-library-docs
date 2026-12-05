# Comparison: Library Autopilot (kwushy)

[kwushy/library-autopilot](https://github.com/kwushy/library-autopilot) is another RuneLite plugin for the
Arceuus Library. It draws a line to the next bookshelf or customer. Its code was read on 2026-12-04
(last pushed 2026-09-30).

## How it works

- **Layout:** it uses the solver from RuneLite's built-in Kourend Library plugin (2018). Only found books
  narrow the layout. Empty searches are recorded but not used for inference, and the duplicated bookcases
  are "not fully supported" (its comment says six; there are five).
- **Routing:** walk to the requested book, then back to the customer. For a new request it alternates
  between Villia and Gracklebone, and goes to Sam only if he gave the current request or an option is on.
- **Efficient mode** (off by default): picks up books you don't hold yet if they add at most *Max detour*
  tiles (default 6, up to 20) to the current leg. After a hand-in it allows three times that for another
  copy of the book just delivered, "since the same book is often requested again".
- **Unknown layout:** it draws a path to the nearest unsearched shelf, or to the nearest shelf that could
  hold the requested book.
- **Paths:** Dijkstra on collision data read from the live scene, with stairs and railing shortcuts found
  in the scene. It learns each staircase's landing tile the first time you use it.
- **State:** the request, layout and last-served customer are cleared on logout and world hop.
- **Extras:** when the inventory is full it says "Claim XP" and outlines the Books of Arcane Knowledge.
  It also outlines the shelf, NPC or staircase the line leads to.

## Route quality, modelled

Both plugins' routing was run through our evaluator (`tools/AutopilotCompare`). Settings: agility 99,
running, 24 layouts spread over all 1,765, tick-perfect play with the measured action times (D-017:
search 3 ticks, dialogue 3 per book, runs rounded up to whole ticks). Library Autopilot's choices were
modelled as described above, but with every trip walked in the best order. That makes these figures an
upper bound for it. They come from our model of its routing, read from its code, not from
running the plugin.

| Strategy | Travel ticks/book | Books/hour | Our rate is |
|---|---|---|---|
| Fast Arceuus Library (optimal policy) | 29.9 | 182 | — |
| Library Autopilot, efficient mode, 18-tile detour | 36.5 | 152 | 20% higher |
| Library Autopilot, efficient mode, 6-tile detour (default) | 43.9 | 128 | 42% higher |
| Library Autopilot, default | 50.0 | 113 | 61% higher |

The gap comes from two things:

- Planning around what you already hold and what's likely to be requested next. 76% of requests are
  already in inventory under the optimal policy.
- Choosing the customer, including Sam, by that same long-run cost rather than by alternation.

## The "same book requested again" premise

Our model draws requests uniformly from the 15 books. A 55-request play session on 2026-12-04 had 3
repeats in 54 consecutive pairs (5.6%). That's in line with the 1-in-15 (6.7%) chance, so there's no sign
that a delivered book is asked for again more often. The data doesn't justify a bigger detour for it.

## Worth adopting

- **Guided search while the layout is unknown.** Done (D-014): the plugin now draws a path to the
  bookcase whose search narrows the layout down most per tick. In simulation that beats both "nearest
  bookcase" and an index-order sweep. The sweep finds the first book in about as many searches but
  walks much further.
- **Full inventory.** Done (D-016): reward books are highlighted when the free slots are fewer than
  the books the trip still needs, and on long runs, where reading costs no time.
- **Learning from the live scene.** Their collision data and staircase landings come from the game, so
  they survive a map change; ours are baked in (`tools/MapDump`). That's a robustness trade-off, not a
  speed one.

## Things we already do that it doesn't

- Exact layout tracking that uses empty searches and the duplicated bookcases, and restarts from a
  contradicting search.
- Remembering the request and the layout across relogs, restarts and hops.
- Reading "busy with another customer" lines.
- Drawing paths the way the game's own pathing walks them.
