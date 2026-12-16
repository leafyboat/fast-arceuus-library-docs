# Arceuus Library: game mechanics

Facts the route optimiser depends on, with sources. Anything marked **assumption** was not confirmed
by a primary source; the model treats it as a parameter where possible.

## The activity

- Three customers stand in the ground-floor central hall and ask for books:

  | Customer | NPC id | Gameval constant | Spawn tile | Wander |
  |---|---|---|---|---|
  | Villia | 7047 | `ARCEUUS_LIBRARY_CUSTOMER_2` | (1627, 3815, 0) | r = 3 |
  | Professor Gracklebone | 7048 | `ARCEUUS_LIBRARY_CUSTOMER_3` | (1627, 3801, 0) | r = 3 |
  | Sam | 7049 | `ARCEUUS_LIBRARY_CUSTOMER_4` | (1640, 3802, 0) | r = 3 |

  Source: OSRS Wiki NPC infoboxes; ids cross-checked with `net.runelite.api.gameval.NpcID`.
- You can only work on **one request at a time**. Other customers say they'll "grab you later when
  you're not busy helping someone else" (wiki dialogue transcripts).
- Right after you deliver a book, that customer says *"Thanks for finding the book. I'll have to think
  up what I need next."* The next request has to come from a **different customer**. (Transcript
  confirmed; **assumption**: the block lifts once you help someone else. This matches player
  experience and RuneLite's tracking.)
- Delivering a requested book gives a *Book of Arcane Knowledge* (Magic XP = 15 × level, or Runecraft
  XP = 5 × level). The reward doesn't depend on the book or the customer, so the only thing to optimise
  is **books delivered per unit time**.
- Books can be held while doing other requests (the wiki's own RuneLite strategy is "collect all the
  books"). They can't be banked, and the drop trick doesn't work.
- **Assumption**: each request is drawn uniformly from the 15 requestable books. Varlamore Envoy is
  never requested (RuneLite config text: "is never asked for"). Nothing suggests customers avoid books
  you're already holding, and the wiki strategy of holding books only works if they don't.

## Book placement

From RuneLite's `Library.java` (Abex, BSD-2):

- 353 bookcase *slots* (indices 0-352) across three floors. Five physical bookcases on the top floor's
  south-west are listed twice (slots 259/239, 260/238, 261/236, 263/234, 265/243), so there are 348
  physical bookcases. Two of those pairs are exactly 22 slots apart, so one layout can put two books in a
  single physical bookcase. (An earlier draft said six; the coordinate data has five exact duplicates.)
- Such a doubled bookcase gives only one of its two books. Layout 332 puts Twill Accord in slot 243 and
  Byrne's Coronation Speech in slot 265, both at (1622, 3790, 2); searching it gave Byrne's (session,
  2026-12-16). Where the other book is then, and whether the later slot always wins, is still open
  ([#12](https://github.com/leafyboat/fast-arceuus-library/issues/12)). By the model, 150 of the 1765
  layouts double-book a bookcase.
- The game picks one of **5 sequences** of the 16 books, plus a start slot `z`, and puts book `k` of the
  sequence into slot `(z + 22k) mod 353`. Step 22 = `353 / 16`.
- So there are **5 × 353 = 1765 possible layouts**. Every layout has exactly one copy of each book.
- Books reshuffle every **80-100 minutes**, and the chat message *"You hear the shifting of books due to
  a mysterious force...or are you just hearing things?"* marks the reshuffle (wiki, 29 Mar 2023
  update). Layouts differ between worlds.
- A bookcase keeps its book after you take it, so you can take a book again after delivering it.
- Searching a bookcase: the player does animation `HUMAN_PICKUPTABLE` (832) and gets either an item
  box showing the book (`InterfaceID.Objectbox.ITEM`) or the game message *"You don't find anything
  useful here."*
- A book the player already holds **still shows up**: *"You find: A letter from Lord Hosidius to the
  Council of Elders. You already have a copy."* (session log, 2026-12-04). Varlamore Envoy showed
  the same way for that player, who holds a copy. Players who haven't started its quest may find nothing
  there (RuneLite's plugin tolerates an empty result at the Envoy's bookcase).

## Rewards and inventory

- The reward per delivery is a *Book of Arcane Knowledge* (item 13513, `ItemID.ARCEUUS_LIBRARY_REWARD`):
  not stackable, can't be banked, 0.2 kg, options Read and Destroy. Reading gives Magic XP of
  15 × level or Runecraft XP of 5 × level (raised from 11× and 4× on 10 Jan 2024) and uses up the book.
  In a session log, consecutive reads finish about a second apart ("You learn some secrets of
  Magic."). Reading doesn't stop the player running to the next stop. (OSRS Wiki, Book of Arcane Knowledge.)
- Dark manuscripts were removed on 10 Jan 2024 along with Kourend Favour. (OSRS Wiki, Dark manuscript.)
- Library books can't be banked and the drop trick doesn't work, so every book held takes its own slot.

## Run energy

From the OSRS Wiki *Energy* page (8 Jan 2025 run energy changes) and the potion pages:

- Energy runs 0-10,000 units, shown as a percentage. `Client.getEnergy()` returns the units.
- Running drains `(60 + 67 × clamp(weight, 0, 64) / 64) × (1 − agility / 300)` units per tick. A stamina
  effect cuts that to 30%. At Agility 99 and 10 kg that's about 0.47% per tick.
- Not running regenerates `floor(agility / 10) + 15` units per tick (24 at 99), 1.3× with full graceful.
- Stamina potion: 20% per dose, and 70% less drain for 2 minutes. Another dose resets the timer to 2
  minutes; it doesn't extend it. `VarbitID.STAMINA_ACTIVE` (25) is 1 while it runs.
- Super energy: 20% per dose. Energy potion: 15% per dose (10% before 19 Aug 2026). Barbarian mixes
  (`BRUTAL_*` item ids) restore the same as their potion, in 2 doses.

## Detecting requests

The customer's chat head widget (`InterfaceID.ChatLeft.HEAD`) has model id = NPC id. The request text
contains the book in `<col=0000ff>...</col>`. Completion text includes "You can have this other
book", "please accept a token of my thanks." or "Thanks, I'll get on with reading it."

## Geometry

- Region 25_59 (id 6459), x 1600-1663, y 3776-3839, floors 0-2.
- Ground floor: one connected space (three wings plus the central hall with the customers).
- Middle floor (plane 1): four separate parts: SW wing, NW wing, NE wing, and a **central ring** around the
  atrium hole. None of them connect to each other on that floor.
- Top floor (plane 2): connected. The SW wing, west corridor, central ring, north hall, NW wing and NE wing all link up.
- Staircases (crowdsourced movement data from mejrs/data_osrs, cross-checked against object
  placements of ids 27851-27856):
  - Ground ↔ middle: SW wing (1617,3794-3797,0 ↔ 1610,·,1), NW wing (1617,3825-3828,0 ↔ 1610,·,1),
    NE wing (1643-1646,3818,0 ↔ ·,3825,1).
  - Middle ↔ top: NW wing (1615,3818-3819,1 ↔ 1608,·,2), SW wing (1621-1622,3791,1 ↔ ·,3798,2),
    NE wing (1643,3828-3829,1 ↔ 1650,·,2), and the **central ring** (1638-1639,3810,1 ↔ ·,3803,2).
  - The central-ring staircase isn't in the Shortest Path plugin's transport list. Without it the
    middle-floor ring looks unreachable. It's the only way into the middle-floor ring: **ground → wing → top
    floor → central ring → down**.
- **Railing jump-downs** (12 Aug 2026 update): from the inner edge of the middle- and top-floor rings
  straight down to the ground-floor atrium. One-way. Need Agility **52** (middle) or **62** (top). They
  give a very fast return from the upper floors to the customers.
- Collision flags come from the Shortest Path plugin's collision map (BSD-2). Every bookcase tile is
  blocked. You search from a cardinally adjacent walkable tile that isn't behind a wall.

## Movement and timing

- 1 game tick = 0.6 s. Running covers 2 tiles per tick, walking 1. Moves are 8-directional; a
  diagonal step needs both flanking cardinal moves to be open.
- The player moves once per tick, so a run of an odd number of tiles ends on a whole tick: 5 tiles
  take 3 ticks, not 2.5. The model rounds every run up to whole ticks (D-017).
- Dialogue (asking for a request, delivering): constant per book. A constant per-book overhead doesn't
  change which policy is optimal, only the books/hour figure.

### Action timings (measured 2026-12-04)

Measured from the developer timing log (`TimingLogPlugin` in `src/test`, read by `tools/TickTimings`) over two
sessions: 20 searches clicked on the way, 17 stair climbs, 3 top-floor railing jumps, 19 customer
visits. Each action counts as **time lost compared with running on**: from the tick the player reaches
the tile they act from, to the tick before their next step, when they click the moment the result
shows. RuneLite stamps a click with the tick that follows it, so a click stamped *t* can move the
player on tick *t*.

| Action | What the log shows | Tick-perfect cost |
|---|---|---|
| Search a bookcase | The search animation starts 2 ticks after you reach the tile, the result 3 ticks after (20 of 20). Clicking a bookcase you already stand at gives the result 3 ticks after the click. | **3 ticks** |
| Stairs | You're on the new floor 2 ticks after reaching the stairs (16 of 17). No sign of a lock after landing. | **2 ticks** |
| Railing jump, top floor | 2 ticks to step onto the railing, 2 to climb over (animation 839), then 2 per floor dropped (14476, 14477). You land 8 ticks after reaching the railing (3 of 3); a landing animation (14478) runs 3 more ticks but you can move during it. | **8 ticks** |
| Railing jump, middle floor | Not measured directly; the same stages with one floor to drop. | **6 ticks** |
| Customer dialogue | The first line shows 1 tick after you reach the customer, each next line 1 tick after you continue. A book always takes 3 lines: the request, your answer, the thanks. That's one visit if you hold the book, two otherwise. | **3 ticks per book** |

**Reading delays a search.** Clicking "Read" on a Book of Arcane Knowledge while arriving at a bookcase
held the search back until the reading stopped: the player reached the bookcase on tick 298 and the
search started on 304, the tick after the last read message. Reading while running costs nothing;
reading as you arrive does.

## Sources

- OSRS Wiki: [Arceuus Library](https://oldschool.runescape.wiki/w/Arceuus_Library),
  [Book of Arcane Knowledge](https://oldschool.runescape.wiki/w/Book_of_Arcane_Knowledge),
  [Energy](https://oldschool.runescape.wiki/w/Energy), [Stamina potion](https://oldschool.runescape.wiki/w/Stamina_potion),
  [Super energy](https://oldschool.runescape.wiki/w/Super_energy), [Energy potion](https://oldschool.runescape.wiki/w/Energy_potion),
  [Sam](https://oldschool.runescape.wiki/w/Sam), [Villia](https://oldschool.runescape.wiki/w/Villia),
  [Professor Gracklebone](https://oldschool.runescape.wiki/w/Professor_Gracklebone), customer dialogue
  transcripts, [Railing (Arceuus Library)](https://oldschool.runescape.wiki/w/Railing_(Arceuus_Library)).
- RuneLite `kourendlibrary` plugin source (`Library.java`, `KourendLibraryPlugin.java`, `Book.java`).
- [Skretzo/shortest-path](https://github.com/Skretzo/shortest-path): `collision-map.zip` region
  `25_59`, `transports.tsv`, `agility_shortcuts.tsv`.
- [mejrs/data_osrs](https://github.com/mejrs/data_osrs): `transports_osrs.json`, `locations/2785x.json`.
