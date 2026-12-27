"""Explainable, provisional draft and strategy engine for Climb.

Scores are heuristic rankings, NOT calibrated win probabilities. The hero workbook
has no direct hero-vs-hero matchup table or opponent draft history.
"""
from __future__ import annotations

import json
from dataclasses import dataclass
from pathlib import Path
from typing import Any, Iterable

ROLES = ["Frontline", "Wildlands", "Central", "Flank", "Guardian"]
SIDES = {"blue", "red"}
PHASES = ["opening_bans", "first_picks", "second_bans", "final_picks", "complete"]

DATA_PATH = Path(__file__).parent / "data" / "heroes_patch_5_1.json"


def _clean(value: Any) -> Any:
    if value in ("—", "-"):
        return None
    return value


@dataclass(frozen=True)
class Hero:
    data: dict[str, Any]

    @property
    def name(self) -> str:
        return str(self.data["Hero"])

    def get(self, field: str, default: Any = None) -> Any:
        value = _clean(self.data.get(field, default))
        return default if value is None else value

    @property
    def roles(self) -> list[str]:
        return [r for r in [self.get("Primary Role"), self.get("Secondary Role")] if r in ROLES]


class ClimbDraftEngine:
    def __init__(self, data_path: Path = DATA_PATH):
        raw = json.loads(data_path.read_text(encoding="utf-8"))
        self.heroes = {row["Hero"]: Hero(row) for row in raw}

    def all_heroes(self) -> list[dict[str, Any]]:
        return [h.data for h in self.heroes.values()]

    def draft_phase(self, blue_picks: list[str], red_picks: list[str], bans: list[str]) -> str:
        total_picks = len(blue_picks) + len(red_picks)
        if len(bans) < 6:
            return "opening_bans"
        if total_picks < 6:
            return "first_picks"
        if len(bans) < 10:
            return "second_bans"
        if total_picks < 10:
            return "final_picks"
        return "complete"

    def validate_state(self, blue_picks: list[str], red_picks: list[str], bans: list[str]) -> None:
        all_names = blue_picks + red_picks + bans
        unknown = sorted(set(all_names) - set(self.heroes))
        if unknown:
            raise ValueError(f"Unknown Icon(s): {', '.join(unknown)}")
        if len(all_names) != len(set(all_names)):
            raise ValueError("An Icon may only appear once across both teams' picks and all bans.")
        if len(blue_picks) > 5 or len(red_picks) > 5 or len(bans) > 10:
            raise ValueError("Draft state exceeds the official 5-pick-per-team / 10-ban limits.")

    def _meta(self, hero: Hero) -> tuple[float, str]:
        """Sample-size-shrunk summary score from workbook rates; 50 is neutral."""
        games = max(0, int(hero.get("Games", 0) or 0))
        rates: list[tuple[float, float]] = []
        for field, weight in [("Patch 5.1 WR", 0.55), ("Recent WR", 0.25), ("Overall WR", 0.20)]:
            value = hero.get(field)
            if isinstance(value, (int, float)):
                # Conservative prior centred on 50%; games reduce the pull of the prior.
                reliability = games / (games + 20.0) if games else 0.0
                shrunk = 0.50 + (float(value) - 0.50) * reliability
                rates.append((shrunk, weight))
        if not rates:
            return 50.0, "No usable win-rate sample in the workbook"
        norm = sum(w for _, w in rates)
        wr = sum(v * w for v, w in rates) / norm
        return 50.0 + (wr - 0.50) * 100.0, f"Sample-adjusted workbook win-rate signal; {games} games"

    def _role_coverage(self, selected_names: list[str]) -> tuple[int, list[str]]:
        """Maximum distinct role assignment among picked Icons (small 5-role search)."""
        heroes = [self.heroes[n] for n in selected_names]
        best = 0
        best_roles: set[str] = set()

        def walk(index: int, used: set[str]) -> None:
            nonlocal best, best_roles
            if index == len(heroes):
                if len(used) > best:
                    best, best_roles = len(used), set(used)
                return
            walk(index + 1, used)
            for role in heroes[index].roles:
                if role not in used:
                    walk(index + 1, used | {role})

        walk(0, set())
        return best, [r for r in ROLES if r not in best_roles]

    def _composition_fit(self, team_names: list[str], candidate: Hero) -> tuple[float, list[str]]:
        """Small, explainable balance heuristic based on the supplied 1-5 fields."""
        fields = ["Initiation", "Crowd Control", "Durability", "Damage", "Mobility", "Teamfight Impact", "Lane Strength", "Scaling", "Peel / Protection"]
        current = [self.heroes[n] for n in team_names]
        # Targets are deliberately broad: a well-rounded 5-Icon composition, not a claimed game formula.
        target = {"Initiation": 3.2, "Crowd Control": 3.2, "Durability": 3.0, "Damage": 3.7,
                  "Mobility": 2.8, "Teamfight Impact": 3.7, "Lane Strength": 3.3,
                  "Scaling": 3.2, "Peel / Protection": 2.8}
        before = self._balance_score(current, fields, target) if current else 50.0
        after = self._balance_score(current + [candidate], fields, target)
        reasons = []
        for field in fields:
            now = sum(float(h.get(field, 0)) for h in current) / max(1, len(current))
            nxt = (sum(float(h.get(field, 0)) for h in current) + float(candidate.get(field, 0))) / (len(current) + 1)
            if abs(target[field] - now) > 0.7 and abs(target[field] - nxt) < abs(target[field] - now):
                reasons.append(f"improves the team's {field.lower()} balance")
        return max(-15.0, min(15.0, (after - before) * 0.35)), reasons

    @staticmethod
    def _balance_score(heroes: list[Hero], fields: list[str], target: dict[str, float]) -> float:
        if not heroes:
            return 50.0
        error = sum(abs(target[f] - sum(float(h.get(f, 0)) for h in heroes) / len(heroes)) for f in fields) / len(fields)
        return max(0.0, 100.0 - error * 18.0)

    def _priority_score(self, hero: Hero) -> float:
        return {"Very High": 100, "High": 80, "Medium": 60, "Low–Medium": 45, "Low": 35}.get(str(hero.get("Draft Priority", "Low")), 35)

    def rank_picks(self, team_names: list[str], unavailable: set[str], limit: int = 8) -> list[dict[str, Any]]:
        base_coverage, missing_roles = self._role_coverage(team_names)
        ranked = []
        for hero in self.heroes.values():
            if hero.name in unavailable:
                continue
            meta, meta_note = self._meta(hero)
            coverage_after, _ = self._role_coverage(team_names + [hero.name])
            role_gain = (coverage_after - base_coverage) * 12.0
            comp_gain, comp_reasons = self._composition_fit(team_names, hero)
            tier = {"S": 100, "A": 82, "B": 65, "C": 48, "D": 32}.get(str(hero.get("Tier", "B")), 50)
            priority = self._priority_score(hero)
            score = 0.40 * meta + 0.20 * tier + 0.15 * priority + 0.15 * min(100.0, role_gain * 7.0) + 0.10 * (50.0 + comp_gain)
            reasons = [meta_note, f"{hero.get('Tier', 'Unknown')} tier; {hero.get('Draft Priority', 'Unknown')} draft priority"]
            if role_gain > 0:
                reasons.append("adds coverage for " + ", ".join(r for r in hero.roles if r in missing_roles))
            reasons.extend(comp_reasons[:2])
            ranked.append({"hero": hero.name, "score": round(score, 1), "score_type": "heuristic_rank_not_win_probability",
                           "primary_role": hero.get("Primary Role"), "secondary_role": hero.get("Secondary Role"),
                           "tier": hero.get("Tier"), "reasons": reasons[:4]})
        return sorted(ranked, key=lambda x: x["score"], reverse=True)[:limit]

    def rank_bans(self, unavailable: set[str], opponent_picks: list[str], limit: int = 8) -> list[dict[str, Any]]:
        ranked = []
        opp_coverage, opp_missing = self._role_coverage(opponent_picks)
        for hero in self.heroes.values():
            if hero.name in unavailable:
                continue
            meta, _ = self._meta(hero)
            priority = self._priority_score(hero)
            tier = {"S": 100, "A": 82, "B": 65, "C": 48, "D": 32}.get(str(hero.get("Tier", "B")), 50)
            # Threat is a meta/priority proxy only; no direct counter table is supplied.
            fit = 8.0 if any(r in opp_missing for r in hero.roles) else 0.0
            score = 0.55 * meta + 0.25 * priority + 0.20 * tier + fit
            ranked.append({"hero": hero.name, "score": round(score, 1), "score_type": "heuristic_threat_rank_not_probability",
                           "primary_role": hero.get("Primary Role"), "reasons": ["strong current workbook meta/priority signal", "could fit an unfilled enemy role" if fit else "high general draft value"]})
        return sorted(ranked, key=lambda x: x["score"], reverse=True)[:limit]

    def infer_opponent_direction(self, enemy_names: list[str]) -> dict[str, Any]:
        if not enemy_names:
            return {"direction": "insufficient_information", "confidence": "low", "reason": "No enemy Icons have been observed yet."}
        hs = [self.heroes[n] for n in enemy_names]
        avg = lambda key: sum(float(h.get(key, 0)) for h in hs) / len(hs)
        initiation, cc, scaling = avg("Initiation"), avg("Crowd Control"), avg("Scaling")
        pick, mobility = avg("Pick Potential"), avg("Mobility")
        if initiation >= 4 and cc >= 3.5:
            direction = "early_engage_and_fighting"
            doctrine = "Bloodrush"
            reason = "The observed Icons show strong initiation and crowd-control profiles."
        elif pick >= 4 and mobility >= 3.5:
            direction = "vision_ambush_and_pick"
            doctrine = "Black Hole"
            reason = "The observed Icons show pick potential and mobility suited to ambushes."
        elif scaling >= 3.8:
            direction = "economy_and_late_scaling"
            doctrine = "Wall Street"
            reason = "The observed Icons have stronger scaling profiles, suggesting a later timing window."
        else:
            direction = "not_yet_clear"
            doctrine = None
            reason = "The current enemy picks do not strongly indicate one tactical direction."
        return {"direction": direction, "doctrine_hypothesis": doctrine, "confidence": "low_to_medium",
                "reason": reason, "warning": "This is a composition-based hypothesis, not a learned opponent tendency."}

    def analyze(self, our_side: str, acting_side: str, action_type: str | None,
                blue_picks: list[str], red_picks: list[str], bans: list[str], limit: int = 5) -> dict[str, Any]:
        our_side, acting_side = our_side.lower(), acting_side.lower()
        if our_side not in SIDES or acting_side not in SIDES:
            raise ValueError("our_side and acting_side must be 'blue' or 'red'.")
        self.validate_state(blue_picks, red_picks, bans)
        if action_type is None:
            phase = self.draft_phase(blue_picks, red_picks, bans)
            action_type = "ban" if phase in ("opening_bans", "second_bans") else "pick"
        if action_type not in ("pick", "ban"):
            raise ValueError("action_type must be 'pick' or 'ban'.")
        our_picks = blue_picks if our_side == "blue" else red_picks
        enemy_picks = red_picks if our_side == "blue" else blue_picks
        unavailable = set(blue_picks + red_picks + bans)
        # action_type is the next action our manager should prepare for, as read from the draft UI.
        if action_type == "pick":
            recommendations = self.rank_picks(our_picks, unavailable, limit)
        else:
            recommendations = self.rank_bans(unavailable, enemy_picks, limit)
        # Predict the same kind of action the draft is on; an enemy ban targets our team.
        if action_type == "pick":
            enemy_predictions = self.rank_picks(enemy_picks, unavailable, 3)
        else:
            enemy_predictions = self.rank_bans(unavailable, our_picks, 3)
        return {
            "phase": self.draft_phase(blue_picks, red_picks, bans),
            "action_type": action_type,
            "acting_side": acting_side,
            "our_turn": acting_side == our_side,
            "recommendations": recommendations,
            "enemy_next_candidates": enemy_predictions,
            "enemy_strategy_hypothesis": self.infer_opponent_direction(enemy_picks),
            "limitations": [
                "Scores are relative heuristics, not win probabilities.",
                "The workbook contains no direct hero-vs-hero counter matrix.",
                "Opponent predictions are not calibrated until historical draft records are collected.",
                "The manual does not publish the complete hidden match simulation formula."
            ]
        }

    def strategy(self, blue_picks: list[str], red_picks: list[str], our_side: str) -> dict[str, Any]:
        self.validate_state(blue_picks, red_picks, [])
        if our_side not in SIDES:
            raise ValueError("our_side must be 'blue' or 'red'.")
        names = blue_picks if our_side == "blue" else red_picks
        if len(names) != 5:
            raise ValueError("Strategy analysis requires all five of your drafted Icons.")
        hs = [self.heroes[n] for n in names]
        avg = lambda key: sum(float(h.get(key, 0)) for h in hs) / len(hs)
        stats = {k: round(avg(k), 2) for k in ["Initiation", "Crowd Control", "Damage", "Durability", "Mobility", "Pick Potential", "Teamfight Impact", "Lane Strength", "Scaling", "Peel / Protection"]}
        if stats["Initiation"] >= 4 and stats["Crowd Control"] >= 3.5 and stats["Lane Strength"] >= 3:
            doctrine, explanation = "Bloodrush", "Your draft has the initiation and control profile to contest fights and pressure early."
        elif stats["Pick Potential"] >= 3.8 and stats["Mobility"] >= 3.2:
            doctrine, explanation = "Black Hole", "Your draft has tools to create picks and use map information to punish isolated opponents."
        else:
            doctrine, explanation = "Wall Street", "Your draft appears better suited to measured objective and economy play than forcing constant fights."
        coverage, missing = self._role_coverage(names)
        return {"recommended_doctrine": doctrine, "explanation": explanation, "role_coverage": coverage,
                "missing_roles": missing, "team_profile_averages": stats,
                "next_step": "Use the doctrine as a starting recommendation, then inspect the live tactics screen before setting the eleven individual controls.",
                "limitations": ["Doctrine selection is a provisional composition heuristic.", "The workbook does not contain player-specific Icon proficiency or full tactical control values."]}
