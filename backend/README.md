# Climb AI Coach — analysis API prototype

## Run locally

```bash
cd backend
python -m venv .venv
# Windows: .venv\Scripts\activate
# macOS/Linux: source .venv/bin/activate
pip install -r requirements.txt
uvicorn app.main:app --reload --host 0.0.0.0 --port 8000
```

Open `http://127.0.0.1:8000/docs` for the API explorer.

## Endpoints

- `GET /health` — service and dataset status.
- `GET /heroes` — the 40-Icon Patch 5.1 dataset as loaded from the supplied workbook.
- `POST /draft/analyze` — current-draft recommendations, bans/picks, and opponent candidate ranking.
- `POST /strategy/analyze` — preliminary doctrine recommendation for a completed five-Icon lineup.
- `GET /tactics/reference` — eleven tactics controls observed from the supplied screenshots; current values are examples, not recommendations.

Example draft request:

```json
{
  "our_side": "blue",
  "acting_side": "blue",
  "action_type": "pick",
  "blue_picks": ["Anchor"],
  "red_picks": ["Cog"],
  "bans": ["Titan", "Rime", "Bolt", "Ember", "Totem", "Grimm"]
}
```

## Important limitations

- The 0–100 values are **relative heuristic ranking scores, not win probabilities**.
- The spreadsheet contains overall/recent/Patch 5.1 win rates, game counts, role labels, draft priority and composition traits. It does **not** contain a direct hero-vs-hero counter matrix.
- The API accepts structured draft state. The Android app now performs local OCR for draft/tactics screen recognition, but the recognized screen state is not yet connected to this API.
- The manual confirms the 20-action draft totals (3 bans per side, 3 picks per side, 2 additional bans per side, then 2 final picks per side). User screenshots expose the eleven settings, but only the first four complete option lists so far.
- Opponent next-pick suggestions are uncalibrated role/meta-based candidates. They must not be presented as true probabilities until enough historical draft sequences are available.
