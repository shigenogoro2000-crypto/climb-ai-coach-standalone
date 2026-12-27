# Climb screen observations from user screenshots

Reference resolution: 720 × 1600 pixels (Android screenshots). These observations are visual evidence from the supplied screenshots, not assumptions about hidden game state.

## Live draft screen

Visible anchors:

- `BAN PHASE · 1/20` — the draft is on action 1 of 20.
- `Your ban` — the current user action is a ban.
- A countdown (`39s`) is visible.
- The active player panel shows the user's side and a `Banning` status; the opposing panel shows a `Bot` participant in this example.
- The left accent beside the `You` panel is blue in the supplied screenshot; the opponent panel accent is red. The observer samples this strip to infer Blue/Red side with a confidence threshold and accepts the result only after two consistent reads.
- The role labels are Frontline, Wildlands, Central, Flank and Guardian.
- Role filters appear as All, FR, WI, CE, FL and GU.
- Icon cards show an icon portrait, name and tier letter; visible names in this sample include Aegis, Titan, Thorn, Anchor, Bastion, Gorehorn, Colossus, Valkyr, Razor, Ember, Wraith, Ravage, Viper, Warg and Sylph.
- The action prompt reads `SELECT AN ICON TO BAN`.

Implementation consequences:

- Use the visible `x/20` counter as the observed action index rather than reconstructing the actor order from assumptions.
- Read the action label (`Your ban`, `Enemy ban`, `Your pick`, `Enemy pick`) and timer from the live screen.
- A name appearing in the picker grid means it is visible/available in the UI; it is NOT proof that it was picked or banned.
- The v0.5 observer compares the picker after the action counter advances and looks for one unique Icon name that disappears or one portrait that becomes strongly dimmed. It requires the same candidate across two consecutive OCR samples and rejects broad changes/scrolling. The final action 20/20 is handled by watching for a changed picker state while the counter remains at 20.
- Keep the `All` filter selected, avoid scrolling, and keep the overlay collapsed during draft actions. No post-selection screenshot was supplied, so the selected-state heuristic is not yet calibrated or verified against the game's actual post-ban/post-pick appearance.
- Blue/Red side is inferred from the sampled team-panel accent beside `You`; the manual override remains available if color evidence is insufficient.

## Team tactics screen

The collapsed summary displays eleven current settings:

| Setting | Value visible in the user's screenshot |
|---|---|
| Lane focus | Central/Flank |
| Wildlands priority | Farming |
| Combat strategy | Hard engage |
| Relic priority | Always |
| Relic tactic | Group 5 |
| Titan tactic | Group 5 |
| Objective combat | Start then turn and fight |
| Titan buff | Group as 5 |
| Tower tactics | Dive |
| Defending | Hard engage |
| End game | Mixed |

The expanded screenshot visibly exposes these option sets:

- Lane focus: Frontline/Central, Central/Flank, All.
- Wildlands priority: Ganking, Farming, Invading.
- Combat strategy: Hard engage, Poke, Wait for numbers.
- Relic priority: Always, Never, Flexible.

The screenshots do not reveal all possible values for the remaining seven controls. We must capture their expanded selectors before treating their option sets as complete.

The `Coach sets tactics when I'm away` checkbox is checked in the supplied screens. This is an in-game Climb setting, separate from this assistant. Climb's own coach may set tactics if the manager has not pressed Ready by the start; Climb AI Coach itself remains observe-and-recommend only.

The displayed current values are a single observed configuration, not a recommended build or universal default.
