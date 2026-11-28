#!/usr/bin/env python3
"""Prepare a data-minimized, reproducible course recommendation benchmark from OULAD.

Raw student identifiers are replaced with deterministic SHA-256 pseudonyms. Only
course registrations, presentation order, and public course metadata are retained.
No learner demographics, assessment answers, or names are exported.
"""

from __future__ import annotations

import argparse
import hashlib
import io
import json
import zipfile
from pathlib import Path
from urllib.request import urlopen

import pandas as pd

DATASET_URL = "https://archive.ics.uci.edu/static/public/349/open+university+learning+analytics+dataset.zip"
PRESENTATION_ORDER = {"2013B": 1, "2013J": 2, "2014B": 3, "2014J": 4}
PSEUDONYM_SALT = b"skillproof-oulad-recommendation-v1"


def sha256_pseudonym(value: object) -> str:
    return hashlib.sha256(PSEUDONYM_SALT + str(value).encode("utf-8")).hexdigest()


def load_csv(archive: zipfile.ZipFile, name: str) -> pd.DataFrame:
    member = next((entry for entry in archive.namelist() if entry.endswith("/" + name) or entry == name), None)
    if member is None:
        raise ValueError(f"OULAD archive does not contain {name}")
    return pd.read_csv(io.BytesIO(archive.read(member)))


def prepare(archive_path: Path, output_dir: Path) -> dict[str, object]:
    with zipfile.ZipFile(archive_path) as archive:
        registrations = load_csv(archive, "studentRegistration.csv")
        courses = load_csv(archive, "courses.csv")
        assessments = load_csv(archive, "assessments.csv")

    registrations = registrations[registrations["code_presentation"].isin(PRESENTATION_ORDER)].copy()
    registrations["student_key"] = registrations["id_student"].map(sha256_pseudonym)
    registrations["presentation_order"] = registrations["code_presentation"].map(PRESENTATION_ORDER)
    registrations["date_registered"] = pd.to_numeric(registrations["date_registration"], errors="coerce")
    interactions = registrations[["student_key", "code_module", "code_presentation", "presentation_order", "date_registered"]]
    interactions = interactions.rename(columns={"code_module": "course_key", "code_presentation": "presentation_key"})
    interactions = interactions.dropna(subset=["student_key", "course_key", "presentation_key"])
    interactions = interactions.sort_values(["student_key", "presentation_order", "date_registered", "course_key"])

    assessments = assessments.groupby(["code_module", "code_presentation"], as_index=False).agg(assessment_count=("id_assessment", "nunique"), assessment_kinds=("assessment_type", lambda values: ",".join(sorted(set(values.dropna().astype(str))))))
    course_rows = courses.merge(assessments, on=["code_module", "code_presentation"], how="left")
    catalog = course_rows.groupby("code_module", as_index=False).agg(
        mean_presentation_days=("module_presentation_length", "mean"),
        mean_assessment_count=("assessment_count", "mean"),
        presentation_count=("code_presentation", "nunique"),
        assessment_kinds=("assessment_kinds", lambda values: ",".join(sorted({kind for row in values.dropna().astype(str) for kind in row.split(",") if kind}))),
    ).rename(columns={"code_module": "course_key"})
    catalog["mean_presentation_days"] = catalog["mean_presentation_days"].round(2)
    catalog["mean_assessment_count"] = catalog["mean_assessment_count"].fillna(0).round(2)

    output_dir.mkdir(parents=True, exist_ok=True)
    interactions_path = output_dir / "course_interactions.csv"
    catalog_path = output_dir / "course_catalog.csv"
    interactions.to_csv(interactions_path, index=False)
    catalog.to_csv(catalog_path, index=False)
    manifest = {
        "dataset": "Open University Learning Analytics Dataset (OULAD)",
        "source_url": DATASET_URL,
        "license": "CC BY 4.0; attribute the original OULAD authors and Open University",
        "preparation": "studentRegistration + courses + assessments; student IDs are SHA-256 pseudonyms; no demographics or answers exported",
        "presentation_order": PRESENTATION_ORDER,
        "interaction_rows": int(len(interactions)),
        "learner_count": int(interactions["student_key"].nunique()),
        "course_count": int(catalog["course_key"].nunique()),
        "files": [interactions_path.name, catalog_path.name],
    }
    (output_dir / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    return manifest


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--archive", type=Path, help="Existing official OULAD zip; downloads it if omitted")
    parser.add_argument("--output", type=Path, default=Path(__file__).parent / "data")
    args = parser.parse_args()
    archive_path = args.archive
    if archive_path is None:
        archive_path = args.output.parent / "oulad-download.zip"
        archive_path.parent.mkdir(parents=True, exist_ok=True)
        if not archive_path.exists():
            with urlopen(DATASET_URL, timeout=120) as response, archive_path.open("wb") as target:
                while chunk := response.read(1024 * 1024):
                    target.write(chunk)
    print(json.dumps(prepare(archive_path, args.output), indent=2))


if __name__ == "__main__":
    main()
