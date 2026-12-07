# Documentation

Design docs for [Fast Arceuus Library](https://github.com/leafyboat/fast-arceuus-library), kept in
their own repository so they don't count toward Plugin Hub update diffs (D-021). Clone this repository
into the plugin's `docs/` folder; the tools and the plugin's CLAUDE.md expect it there. Start here.

| Document | What's in it |
|---|---|
| [research/game-mechanics.md](research/game-mechanics.md) | How the Arceuus Library works: customers, layouts, geometry, timings, sources |
| [research/library-autopilot.md](research/library-autopilot.md) | Comparison with the Library Autopilot plugin: its approach, modelled route quality, ideas worth adopting |
| [design/optimization-model.md](design/optimization-model.md) | The MDP model, Bellman equations, solver, online planning, assumptions |
| [design/architecture.md](design/architecture.md) | Code layout and runtime data flow inside RuneLite |
| [analysis/](analysis/) | Generated strategy comparisons (`./gradlew analyze`), the player-state factor check and the world-hop analysis |
| [decisions.md](decisions.md) | Design decisions (ADR-style) |
| [compliance.md](compliance.md) | How the plugin stays within Jagex and RuneLite rules |
| [release.md](release.md) | How the Plugin Hub builds the plugin, the submission steps and a draft PR description |
| [logbook.md](logbook.md) | Chronological progress notes and open questions |
| [images/](images/) | The plugin README's charts, light and dark (`StrategyChart`, `XpChart`) |
