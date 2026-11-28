#!/usr/bin/env python3
"""Temporal offline evaluation: content-based baseline vs hybrid ranker."""

from __future__ import annotations

import argparse
import json
from itertools import product
from pathlib import Path

import numpy as np
import pandas as pd
from sklearn.feature_extraction import DictVectorizer
from sklearn.metrics.pairwise import cosine_similarity


def feature_matrix(catalog: pd.DataFrame) -> tuple[list[str], np.ndarray]:
    rows = []
    for row in catalog.to_dict("records"):
        rows.append({
            "days": float(row.get("mean_presentation_days", 0) or 0) / 300.0,
            "assessments": float(row.get("mean_assessment_count", 0) or 0) / 10.0,
            **{f"assessment:{kind}": 1.0 for kind in str(row.get("assessment_kinds", "")).split(",") if kind},
        })
    vectorizer = DictVectorizer(sparse=False)
    matrix = vectorizer.fit_transform(rows).astype(float)
    norms = np.linalg.norm(matrix, axis=1, keepdims=True)
    return catalog["course_key"].astype(str).tolist(), matrix / np.maximum(norms, 1e-12)


def build_train_stats(train: pd.DataFrame, items: list[str]) -> tuple[np.ndarray, np.ndarray]:
    matrix = pd.crosstab(train["student_key"], train["course_key"].astype(str)).reindex(columns=items, fill_value=0).to_numpy(dtype=float)
    norms = np.linalg.norm(matrix, axis=0)
    similarity = matrix.T @ matrix
    similarity /= np.maximum(np.outer(norms, norms), 1e-12)
    popularity = train["course_key"].astype(str).value_counts().reindex(items, fill_value=0).to_numpy(dtype=float)
    return similarity, popularity


def rank_scores(user_history: list[str], items: list[str], features: np.ndarray, stats: tuple[np.ndarray, np.ndarray],
                weights: tuple[float, float, float]) -> list[tuple[str, float]]:
    index = {item: i for i, item in enumerate(items)}
    history = [item for item in user_history if item in index]
    content = np.zeros(len(items), dtype=float)
    collaborative = np.zeros(len(items), dtype=float)
    similarity, popularity_counts = stats
    popularity = popularity_counts.copy()
    if history:
        profile = features[[index[item] for item in history]].mean(axis=0, keepdims=True)
        profile /= max(float(np.linalg.norm(profile)), 1e-12)
        content = cosine_similarity(profile, features)[0]
        collaborative = np.max(similarity[[index[item] for item in history]], axis=0)
    for seen in history:
        content[index[seen]] = -1.0
        collaborative[index[seen]] = -1.0
        popularity[index[seen]] = -1.0
    def normalize(scores: np.ndarray) -> np.ndarray:
        valid = scores >= 0
        result = np.zeros_like(scores)
        if valid.any():
            low, high = scores[valid].min(), scores[valid].max()
            result[valid] = (scores[valid] - low) / (high - low) if high > low else 1.0
        result[~valid] = -1.0
        return result
    combined = weights[0] * normalize(content) + weights[1] * normalize(collaborative) + weights[2] * normalize(popularity)
    return sorted(zip(items, combined.tolist()), key=lambda pair: (-pair[1], pair[0]))


def evaluate(train: pd.DataFrame, test: pd.DataFrame, items: list[str], features: np.ndarray,
             weights: tuple[float, float, float], ks: tuple[int, ...]) -> dict[str, object]:
    stats = build_train_stats(train, items)
    histories = train.groupby("student_key")["course_key"].apply(lambda values: list(dict.fromkeys(values.astype(str))))
    targets = test.groupby("student_key")["course_key"].apply(lambda values: set(values.astype(str)))
    metric_sums = {metric: {k: 0.0 for k in ks} for metric in ("precision", "recall", "ndcg")}
    evaluated = 0
    for learner, relevant in targets.items():
        history = histories.get(learner, [])
        if not history:
            continue
        relevant = relevant.difference(history)
        if not relevant:
            continue
        ranked = [item for item, score in rank_scores(history, items, features, stats, weights) if score >= 0]
        if not ranked:
            continue
        evaluated += 1
        for k in ks:
            top = ranked[:k]
            hits = [1 if item in relevant else 0 for item in top]
            metric_sums["precision"][k] += sum(hits) / k
            metric_sums["recall"][k] += sum(hits) / len(relevant)
            dcg = sum(hit / np.log2(position + 2) for position, hit in enumerate(hits))
            ideal = sum(1 / np.log2(position + 2) for position in range(min(len(relevant), k)))
            metric_sums["ndcg"][k] += dcg / ideal if ideal else 0.0
    return {"evaluated_learners": evaluated, **{name: {f"@{k}": round(value / evaluated, 6) if evaluated else None for k, value in values.items()} for name, values in metric_sums.items()}}


def choose_hybrid_weights(train: pd.DataFrame, validation: pd.DataFrame, items: list[str], features: np.ndarray,
                          ks: tuple[int, ...]) -> tuple[float, float, float]:
    candidates = [(a, b, 1 - a - b) for a, b in product((0.0, 0.25, 0.5, 0.75, 1.0), repeat=2) if a + b <= 1.0]
    best = (0.5, 0.25, 0.25)
    best_score = -1.0
    for weights in candidates:
        result = evaluate(train, validation, items, features, weights, ks)
        score = result["ndcg"][f"@{max(ks)}"]
        if score is not None and score > best_score:
            best, best_score = weights, score
    return best


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--data", type=Path, default=Path(__file__).parent / "data")
    parser.add_argument("--output", type=Path, default=Path(__file__).parent / "results.json")
    parser.add_argument("--validation-period", default="2014B")
    parser.add_argument("--test-period", default="2014J")
    args = parser.parse_args()
    interactions = pd.read_csv(args.data / "course_interactions.csv")
    catalog = pd.read_csv(args.data / "course_catalog.csv")
    order = {"2013B": 1, "2013J": 2, "2014B": 3, "2014J": 4}
    if args.validation_period not in order or args.test_period not in order or order[args.validation_period] >= order[args.test_period]:
        raise SystemExit("Validation period must precede test period (supported periods: 2013B, 2013J, 2014B, 2014J).")
    items, features = feature_matrix(catalog)
    validation_order, test_order = order[args.validation_period], order[args.test_period]
    initial_train = interactions[interactions.presentation_order < validation_order]
    validation = interactions[interactions.presentation_order == validation_order]
    final_train = interactions[interactions.presentation_order < test_order]
    test = interactions[interactions.presentation_order == test_order]
    ks = (1, 3, 5)
    weights = choose_hybrid_weights(initial_train, validation, items, features, ks)
    baseline = evaluate(final_train, test, items, features, (1.0, 0.0, 0.0), ks)
    hybrid = evaluate(final_train, test, items, features, weights, ks)
    result = {
        "dataset": "OULAD",
        "split": {"validation_train_before": args.validation_period, "validation_period": args.validation_period,
                  "test_train_before": args.test_period, "test_period": args.test_period},
        "relevance": "next-period module registration not previously seen by the learner",
        "candidate_count": len(items),
        "weights_selected_on_validation": {"content": weights[0], "collaborative": weights[1], "popularity": weights[2]},
        "content_based_baseline": baseline,
        "hybrid_ranker": hybrid,
        "limitations": ["OULAD contains only seven anonymized module codes and sparse metadata; results are a reproducible method benchmark, not a claim of production-scale course diversity.", "Learners without historical registrations are excluded from personalized metrics and use the popularity fallback.", "Course identifiers are excluded from content features to avoid identity leakage; available metadata features are presentation duration and assessment types/counts."],
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(result, indent=2))


if __name__ == "__main__":
    main()
