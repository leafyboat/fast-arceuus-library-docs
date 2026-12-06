# Releasing on the Plugin Hub

How this plugin gets to players, and the steps that need the maintainer. Background in D-019.

## What the Hub builds

A Plugin Hub entry is a file in [runelite/plugin-hub](https://github.com/runelite/plugin-hub) naming a
public repository and a commit. The Hub's CI checks out that commit and, because
`runelite-plugin.properties` sets `build=standard`, replaces our Gradle files and compiles only
`src/main/java` and `src/main/resources`. There is no release branch or release repository: a release
is a commit. Tests, tools and the timing log plugin never reach players, and the docs are in their
own repository (D-021).

Review covers security and the Hub's rules ([compliance.md](compliance.md)), not whether the plugin
works. An AI review bot reviews alongside the maintainers; it skips plugins over 200k tokens, and our
shipped code is far below that.

## Before the first submission

1. **Check it in game.** Run `./gradlew run`, enable the plugin and play a few deliveries. Check that the
   settings panel shows Display, Inventory and Movement; that the layout is found and the route drawn;
   that the info box shows books/hour once the solve finishes; and that the reward-book and potion
   outlines appear. Done for 1.0.0 on 2026-12-05.
2. **Icon.** Done: `icon.png` at the repository root is 48×72 px (the Hub's maximum), a transparent
   PNG of under 4 KB. RuneLite draws it unscaled on a dark row, and only for Hub installs, so it doesn't
   show in `./gradlew run`.
3. **The repository is public** on GitHub. Its history has no logs or build output.
4. **Tag the release.** `git tag -a v1.0.0 -m "Fast Arceuus Library 1.0.0"` on the commit to submit,
   then `git push origin v1.0.0`. Release tags are annotated (`v1.0.1` is the one lightweight exception).
5. **Open the Hub PR.** Fork `runelite/plugin-hub`, create a branch, and add `plugins/fast-arceuus-library`:

   ```
   repository=https://github.com/leafyboat/fast-arceuus-library.git
   commit=<full 40-character hash of v1.0.0>
   ```

   Use the description below. If the `build` check or the "RuneLite Plugin Hub Checks" comment asks for
   changes, fix them here, push, and update `commit=` in the same PR rather than opening a new one.
6. **Optional, in good faith.** Let kwushy know that Library Autopilot is credited for two ideas. Ask
   mejrs whether they're happy for the staircase rows from data_osrs, which declares no licence, to be
   used; or confirm each staircase in game with the timing log and record them as our own observations.

## Updates

Each update is a new PR to `runelite/plugin-hub` that changes `commit=` (and `version=` in
`runelite-plugin.properties`, if bumped). Config keys must not be renamed without a migration.

The repository's rulesets keep every pinned commit reachable: `main` can't be force-pushed or deleted,
and `v*` tags can't be moved or deleted. A fix after tagging gets a new version and tag (`v1.0.1`).

The Hub's web page shows the README from the pinned commit, so README changes reach it only with the
next update. It rewrites relative links and `<img src>` to GitHub at that commit, but not
`<source srcset>`: the dark-mode charts in `<picture>` need absolute `raw.githubusercontent.com` URLs,
or they break for visitors whose system is in dark mode. Since 1.0.3 every chart loads from this
repository's `main`, so the Hub page shows the latest charts for every version.

## Draft PR description

> **Add Fast Arceuus Library**
>
> Fast Arceuus Library plans book-collection routes for the Arceuus Library. It finds the layout the way
> the built-in Kourend Library plugin does, then solves the activity for that layout and draws the route
> that minimises the average time per book from the player's current state: books held, the current
> request, position and the customer last helped. It also outlines reward books to read on the way and
> the energy potion to drink when run energy is low.
>
> - Overlays only. It adds, removes or changes no menu entries and sends no input.
> - No network requests; all data is bundled.
> - Reads only what the client shows the player: their own searches, customer dialogue, inventory,
>   position and run energy.
> - `build=standard`, no dependencies. Solving runs once per layout on a background thread.
> - Reuses data from RuneLite's Kourend Library plugin (original BSD 2-Clause headers kept), the Shortest
>   Path plugin and mejrs/data_osrs; see `THIRD_PARTY_NOTICES.md`.
> - How it differs: the built-in plugin and Library Autopilot point at the requested book (Autopilot can
>   add short detours); this plugin decides which other books to carry and when to restock, solved for
>   the layout.
> - Written with help from Claude Code (the commits say so), checked in game, with unit tests.
