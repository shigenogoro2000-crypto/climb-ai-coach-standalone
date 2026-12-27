from __future__ import annotations
from typing import Literal
import os
import secrets
from fastapi import Depends, FastAPI, Header, HTTPException
from pydantic import BaseModel, Field
from .engine import ClimbDraftEngine
from .tactics_reference import get_tactics_reference

def require_key(x_api_key: str = Header(default="")):
    key = os.environ.get("CLIMB_API_KEY", "")
    if key and not secrets.compare_digest(x_api_key.encode(), key.encode()):
        raise HTTPException(status_code=401, detail="Bad API key")

app = FastAPI(dependencies=[Depends(require_key)], title="Climb AI Coach API", version="0.1.0", description="Draft and strategy analysis prototype; recommendations are heuristics, not win probabilities.")
engine = ClimbDraftEngine()

class DraftRequest(BaseModel):
    our_side: Literal["blue", "red"]
    acting_side: Literal["blue", "red"]
    action_type: Literal["pick", "ban"] | None = None
    blue_picks: list[str] = Field(default_factory=list)
    red_picks: list[str] = Field(default_factory=list)
    bans: list[str] = Field(default_factory=list)
    limit: int = Field(default=5, ge=1, le=10)

class StrategyRequest(BaseModel):
    our_side: Literal["blue", "red"]
    blue_picks: list[str]
    red_picks: list[str]

@app.get("/health")
def health():
    return {"status": "ok", "service": "climb-ai-coach", "heroes_loaded": len(engine.heroes), "dataset": "Patch 5.1"}

@app.get("/tactics/reference")
def tactics_reference():
    return get_tactics_reference()

@app.get("/heroes")
def heroes():
    return {"dataset": "Patch 5.1", "count": len(engine.heroes), "heroes": engine.all_heroes()}

@app.post("/draft/analyze")
def analyze_draft(request: DraftRequest):
    try:
        return engine.analyze(request.our_side, request.acting_side, request.action_type,
                              request.blue_picks, request.red_picks, request.bans, request.limit)
    except ValueError as exc:
        raise HTTPException(status_code=422, detail=str(exc)) from exc

@app.post("/strategy/analyze")
def analyze_strategy(request: StrategyRequest):
    try:
        return engine.strategy(request.blue_picks, request.red_picks, request.our_side)
    except ValueError as exc:
        raise HTTPException(status_code=422, detail=str(exc)) from exc
