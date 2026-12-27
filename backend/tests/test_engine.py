from app.engine import ClimbDraftEngine
import pytest

@pytest.fixture
def engine():
    return ClimbDraftEngine()

def test_loads_40_icons(engine):
    assert len(engine.heroes) == 40

def test_phase_transitions(engine):
    assert engine.draft_phase([], [], []) == "opening_bans"
    assert engine.draft_phase([], [], ["Anchor", "Titan", "Warg", "Rook", "Valkyr", "Cog"]) == "first_picks"
    assert engine.draft_phase(["Anchor", "Titan", "Warg"], ["Cog", "Ember", "Rime"], ["Rook", "Valkyr", "Bolt", "Grimm", "Hawk", "Seraph"]) == "second_bans"
    assert engine.draft_phase(["Anchor", "Titan", "Warg"], ["Cog", "Ember", "Rime"], ["Rook", "Valkyr", "Bolt", "Grimm", "Hawk", "Seraph", "Totem", "Volt", "Hex", "Nova"]) == "final_picks"
    assert engine.draft_phase(["Anchor", "Titan", "Warg", "Rook", "Valkyr"], ["Cog", "Ember", "Rime", "Bolt", "Grimm"], ["Hawk", "Seraph", "Totem", "Volt", "Hex", "Nova", "Pyra", "Vex", "Mortar", "Rapier"]) == "complete"

def test_recommendations_exclude_picked_and_banned(engine):
    result = engine.analyze("blue", "blue", "pick", ["Anchor"], ["Cog"], ["Titan"])
    names = [x["hero"] for x in result["recommendations"]]
    assert "Anchor" not in names
    assert "Cog" not in names
    assert "Titan" not in names
    assert result["recommendations"]

def test_duplicate_icon_rejected(engine):
    with pytest.raises(ValueError):
        engine.validate_state(["Anchor"], ["Anchor"], [])

def test_strategy_requires_five_icons(engine):
    with pytest.raises(ValueError):
        engine.strategy(["Anchor"], [], "blue")

def test_tactics_reference_has_eleven_controls():
    from app.tactics_reference import get_tactics_reference
    result = get_tactics_reference()
    assert result["settings_count"] == 11
    assert result["settings"][0]["visible_options"] == ["Frontline/Central", "Central/Flank", "All"]
    assert result["settings"][-1]["options_status"] == "options_not_yet_captured"
    assert "not an AI recommendation" in result["important_note"]

def test_enemy_prediction_follows_action_type(engine):
    result = engine.analyze("blue", "red", "ban", [], [], [])
    assert result["our_turn"] is False
    assert result["enemy_next_candidates"][0]["score_type"].startswith("heuristic_threat")
