from __future__ import annotations

import re
from collections import Counter
from typing import Any

import numpy as np
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.metrics.pairwise import cosine_similarity

from .models import RecommendationRequest


MODEL_VERSION = "skillproof-hybrid-content-skill-collaborative-v1"
BASELINE_VERSION = "skillproof-content-baseline-v1"


def _normalise(values: list[float]) -> list[float]:
    maximum = max(values, default=0.0)
    if maximum <= 0:
        return [0.0 for _ in values]
    return [max(0.0, value) / maximum for value in values]


def _tokens(value: str) -> set[str]:
    return {token for token in re.findall(r"[\w+#.-]+", value.casefold()) if len(token) > 1}


def recommend(request: RecommendationRequest, model: str = "hybrid") -> dict[str, Any]:
    eligible = [
        item for item in request.candidates
        if item.id not in request.completed_ids and item.id not in request.active_ids
    ]
    if not eligible:
        return {"model_version": MODEL_VERSION, "items": []}

    query = " ".join([request.query, request.learning_goal, *request.interests]).strip()
    candidate_docs = [
        " ".join([item.title, item.summary, *item.skills, *item.prerequisites, item.difficulty or ""])
        for item in eligible
    ]
    # Content representation is fit on the candidate set only; learner query is transformed
    # by the same vocabulary to avoid relying on opaque course IDs as features.
    vectorizer = TfidfVectorizer(ngram_range=(1, 2), sublinear_tf=True, strip_accents="unicode")
    try:
        matrix = vectorizer.fit_transform([*candidate_docs, query or "learning course"])
        query_vector = matrix[-1]
        content = cosine_similarity(matrix[:-1], query_vector).reshape(-1).tolist()
    except ValueError:
        content = [0.0] * len(eligible)

    goals = _tokens(query)
    skill_levels = {key.casefold(): max(0.0, min(1.0, value)) for key, value in request.skill_levels.items()}
    skill = []
    for item in eligible:
        item_skills = {name.casefold() for name in item.skills}
        exact = sum(1 for name in item_skills if name in skill_levels)
        lexical = len(goals & _tokens(" ".join(item.skills))) / max(1, len(goals))
        # Prefer a course that teaches a targeted skill and avoid over-ranking skills the
        # learner already reports as mastered. The UI explanation is emitted below.
        target_fit = sum(1.0 - skill_levels[name] for name in item_skills if name in skill_levels)
        skill.append((0.65 * min(1.0, target_fit / max(1, len(item_skills))) + 0.35 * lexical) if exact or lexical else 0.0)

    collaborative = _normalise([item.collaborative_score for item in eligible])
    popularity = _normalise([item.popularity for item in eligible])
    content_norm = _normalise(content)
    skill_norm = _normalise(skill)
    is_baseline = model == "content"
    ranked: list[dict[str, Any]] = []
    for index, item in enumerate(eligible):
        if is_baseline:
            score = 0.75 * content_norm[index] + 0.25 * skill_norm[index]
            version = BASELINE_VERSION
        else:
            # Reweight available signals instead of awarding implicit zeros when the
            # learner is new or the candidate has no collaborative history.
            components = [
                ("content", content_norm[index], 0.40),
                ("skill", skill_norm[index], 0.30),
                ("collaborative", collaborative[index], 0.20),
                ("popularity", popularity[index], 0.10),
            ]
            available_weight = sum(weight for _, value, weight in components if value > 0)
            score = sum(value * weight for _, value, weight in components) / max(0.01, available_weight)
            version = MODEL_VERSION
        matched = sorted(goals & _tokens(" ".join([item.title, item.summary, *item.skills])))
        reasons = []
        if matched:
            reasons.append("Matches your goal: " + ", ".join(matched[:4]))
        elif skill_norm[index] > 0:
            reasons.append("Builds a skill in your learning profile")
        if collaborative[index] > 0:
            reasons.append("Learners with a similar completed-course history chose this")
        if popularity[index] > 0:
            reasons.append("Popular with learners recently")
        if not reasons:
            reasons.append("Suggested from the published course catalog")
        ranked.append({
            "id": item.id,
            "target_type": item.target_type,
            "score": round(float(np.clip(score, 0.0, 1.0)), 6),
            "model_version": version,
            "reasons": reasons,
            "signal_scores": {
                "content": round(content_norm[index], 6),
                "skill": round(skill_norm[index], 6),
                "collaborative": round(collaborative[index], 6),
                "popularity": round(popularity[index], 6),
            },
        })
    ranked.sort(key=lambda row: (-row["score"], row["id"]))
    for position, row in enumerate(ranked[:request.limit], start=1):
        row["position"] = position
    return {"model_version": BASELINE_VERSION if is_baseline else MODEL_VERSION, "items": ranked[:request.limit]}
