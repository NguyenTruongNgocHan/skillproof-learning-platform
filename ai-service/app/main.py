from __future__ import annotations

import os
import secrets

import httpx
from fastapi import Depends, FastAPI, Header, HTTPException, status

from .models import ChatRequest, ChatResponse, RecommendationRequest
from .rag import answer
from .recommendation import recommend


app = FastAPI(title="SkillProof AI Service", version="1.0.0", docs_url=None, redoc_url=None)
INTERNAL_TOKEN = os.getenv("AI_INTERNAL_TOKEN", "").strip()


def require_internal_token(x_skillproof_internal_token: str | None = Header(default=None)) -> None:
    if not INTERNAL_TOKEN or INTERNAL_TOKEN == "local-ai-token-change-me":
        raise HTTPException(status_code=status.HTTP_503_SERVICE_UNAVAILABLE, detail="AI internal authentication is not configured")
    if not x_skillproof_internal_token or not secrets.compare_digest(x_skillproof_internal_token, INTERNAL_TOKEN):
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Invalid internal service credential")


@app.get("/health")
async def health() -> dict[str, str]:
    return {"status": "UP", "service": "skillproof-ai"}


@app.post("/internal/recommendations", dependencies=[Depends(require_internal_token)])
async def recommendations(request: RecommendationRequest, model: str = "hybrid") -> dict:
    if model not in {"hybrid", "content"}:
        raise HTTPException(status_code=422, detail="model must be hybrid or content")
    return recommend(request, model=model)


@app.post("/internal/chat", response_model=ChatResponse, dependencies=[Depends(require_internal_token)])
async def chat(request: ChatRequest) -> ChatResponse:
    try:
        return await answer(request)
    except httpx.ConnectError as exc:
        raise HTTPException(status_code=503, detail="Configured LLM provider is unavailable") from exc
    except httpx.TimeoutException as exc:
        raise HTTPException(status_code=504, detail="LLM request timed out") from exc
    except httpx.HTTPStatusError as exc:
        raise HTTPException(status_code=502, detail="Configured LLM provider returned an error") from exc
    except RuntimeError as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc
