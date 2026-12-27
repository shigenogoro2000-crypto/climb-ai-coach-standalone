"""Source-grounded Climb tactics controls captured from the user's screenshots.

Observed values are examples from the submitted screenshots, not recommended defaults.
Options are only listed where they are actually visible in the screenshots or described
in the official manual. Unknown options are intentionally left unknown.
"""

TACTICS_REFERENCE = [
    {
        "key": "lane_focus",
        "label": "Lane focus",
        "observed_value": "Central/Flank",
        "visible_options": ["Frontline/Central", "Central/Flank", "All"],
        "options_status": "visible_in_expanded_screenshot",
    },
    {
        "key": "wildlands_priority",
        "label": "Wildlands priority",
        "observed_value": "Farming",
        "visible_options": ["Ganking", "Farming", "Invading"],
        "options_status": "visible_in_expanded_screenshot",
    },
    {
        "key": "combat_strategy",
        "label": "Combat strategy",
        "observed_value": "Hard engage",
        "visible_options": ["Hard engage", "Poke", "Wait for numbers"],
        "options_status": "visible_in_expanded_screenshot",
    },
    {
        "key": "relic_priority",
        "label": "Relic priority",
        "observed_value": "Always",
        "visible_options": ["Always", "Never", "Flexible"],
        "options_status": "visible_in_expanded_screenshot",
    },
    {"key": "relic_tactic", "label": "Relic tactic", "observed_value": "Group 5", "visible_options": None, "options_status": "options_not_yet_captured"},
    {"key": "titan_tactic", "label": "Titan tactic", "observed_value": "Group 5", "visible_options": None, "options_status": "options_not_yet_captured"},
    {"key": "objective_combat", "label": "Objective combat", "observed_value": "Start then turn and fight", "visible_options": None, "options_status": "options_not_yet_captured"},
    {"key": "titan_buff", "label": "Titan buff", "observed_value": "Group as 5", "visible_options": None, "options_status": "options_not_yet_captured"},
    {"key": "tower_tactics", "label": "Tower tactics", "observed_value": "Dive", "visible_options": None, "options_status": "options_not_yet_captured"},
    {"key": "defending", "label": "Defending", "observed_value": "Hard engage", "visible_options": None, "options_status": "options_not_yet_captured"},
    {"key": "end_game", "label": "End game", "observed_value": "Mixed", "visible_options": None, "options_status": "options_not_yet_captured"},
]


def get_tactics_reference() -> dict:
    return {
        "source": "user_submitted_climb_tactics_screenshots",
        "settings_count": len(TACTICS_REFERENCE),
        "settings": TACTICS_REFERENCE,
        "important_note": "observed_value records the values visible in one screenshot; it is not an AI recommendation or a universal default.",
        "unavailable": [
            "complete option lists for the final seven controls",
            "the game's internal tactical scoring formula",
            "verified mapping from each Icon attribute to each tactic control",
        ],
    }
