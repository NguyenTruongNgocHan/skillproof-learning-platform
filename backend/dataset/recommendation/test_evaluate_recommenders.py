import unittest

import numpy as np
import pandas as pd

from evaluate_recommenders import build_train_stats, evaluate, feature_matrix, rank_scores


class RecommendationEvaluationTest(unittest.TestCase):
    def setUp(self):
        self.catalog = pd.DataFrame([
            {"course_key": "A", "mean_presentation_days": 200, "mean_assessment_count": 2, "assessment_kinds": "TMA"},
            {"course_key": "B", "mean_presentation_days": 220, "mean_assessment_count": 3, "assessment_kinds": "TMA,Exam"},
            {"course_key": "C", "mean_presentation_days": 280, "mean_assessment_count": 8, "assessment_kinds": "CMA,Exam"},
        ])
        self.items, self.features = feature_matrix(self.catalog)
        self.train = pd.DataFrame([
            {"student_key": "u1", "course_key": "A"},
            {"student_key": "u2", "course_key": "A"},
            {"student_key": "u2", "course_key": "B"},
            {"student_key": "u3", "course_key": "C"},
        ])

    def test_content_features_do_not_encode_course_identity(self):
        self.assertEqual(self.features.shape, (3, 5))
        self.assertTrue(np.isfinite(self.features).all())

    def test_ranker_excludes_previously_seen_courses(self):
        stats = build_train_stats(self.train, self.items)
        ranked = rank_scores(["A"], self.items, self.features, stats, (0.5, 0.25, 0.25))
        self.assertNotIn("A", [item for item, score in ranked if score >= 0])
        self.assertEqual(len([item for item, score in ranked if score >= 0]), 2)

    def test_evaluation_returns_finite_metrics_for_eligible_learners(self):
        test = pd.DataFrame([
            {"student_key": "u1", "course_key": "B"},
            {"student_key": "u2", "course_key": "C"},
        ])
        result = evaluate(self.train, test, self.items, self.features, (0.5, 0.25, 0.25), (1, 3))
        self.assertEqual(result["evaluated_learners"], 2)
        for metric in ("precision", "recall", "ndcg"):
            self.assertTrue(0 <= result[metric]["@1"] <= 1)
            self.assertTrue(0 <= result[metric]["@3"] <= 1)


if __name__ == "__main__":
    unittest.main()
