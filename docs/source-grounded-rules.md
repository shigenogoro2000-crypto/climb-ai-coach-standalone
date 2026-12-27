# Source-grounded rules and data notes

## Official Climb manual

Source: https://play.necgg.com/manual (reviewed 27 December 2026).

- Climb is a five-versus-five esports club management simulation. Managers sign players, hire staff, set the draft and tactics, then watch a simulated play-by-play match.
- A team fields one player in each of five roles: Frontline, Wildlands, Central, Flank and Guardian. Some Icons can fill a second role.
- The draft has 20 actions: three bans per team, three picks per team, two more bans per team, and the last two picks per team.
- An Icon can only be picked once per match, and a banned Icon cannot be picked by either team.
- The draft runs live with a timer on each step. If the manager is away, the in-game coach drafts; coach and analyst draft skill affect that behavior.
- Draft quality weighs meta strength, lane matchups and tactical fit.
- There are eleven tactic settings, including lane focus, Wildlands priority, combat style, Relic/Titan play, tower diving, defending and end-game speed.
- Three doctrines set the tactics as a group: Bloodrush (fighting/early pressure), Wall Street (economy/objective trading), Black Hole (vision/ambush/map control).
- Tactics must fit the drafted Icons. The game also supports per-player roaming and aggression instructions.
- After each draft there is a two-minute tactics step before match start.
- Player skill matters most, then draft, then strategy, followed by a smaller luck factor.

The manual does not disclose the complete match simulation formula, every tactical control option, or the exact pick/ban actor sequence. The live UI's action indicator should be read rather than assuming undocumented sequencing.

## Supplied workbook

Source: `Climb Hero Database.xlsx`, sheet `Patch 5.1`, range `A2:AD42`.

- 40 Icons, 30 columns.
- Includes tier, primary/secondary role, strategic identity, overall/recent/Patch 5.1 win rates, game counts, draft priority, ability tags and composition ratings.
- Does not include per-player Icon proficiency, direct hero-vs-hero counter rates, team-vs-team win rates, or match-by-match drafts.

The workbook is preserved as supplied in JSON in `backend/app/data/heroes_patch_5_1.json`. Numeric recommendation weights in `engine.py` are prototype heuristics and must be tuned against match outcomes.

## User-supplied screen evidence

See `docs/screens-observed.md`. The draft screenshot confirms the visible `BAN PHASE · 1/20` counter, `Your ban` action text and countdown. The tactics screenshots expose all eleven current values, but only the first four option sets.
