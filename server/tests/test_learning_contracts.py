import unittest

from pydantic import ValidationError

from app.services.learning_contracts import ProposedPlan, normalize_quiz_payload


def plan(*tools):
    return {"goals": [{
        "type": "ORGANIZE", "title": "整理", "reason": "刚结束一节课",
        "steps": [{"tool": name, "params": {}} for name in tools],
    }]}


class LearningContractTest(unittest.TestCase):
    def test_valid_order_only_plan(self):
        obj = plan("summarize_recording", "extract_assignments", "generate_quiz")
        self.assertEqual(ProposedPlan.model_validate(obj).model_dump(), obj)

    def test_reject_mutating_parameters_and_unknown_tools(self):
        injected = plan("summarize_recording", "generate_quiz")
        injected["goals"][0]["steps"][0]["params"] = {"courseId": "wrong-course"}
        for obj in [injected, plan("generate_quiz", "delete_data"), plan("update_mastery", "generate_quiz")]:
            with self.assertRaises(ValidationError):
                ProposedPlan.model_validate(obj)

    def test_reject_duplicate_empty_and_malformed_plans(self):
        for obj in [plan("generate_quiz", "generate_quiz"), plan("generate_quiz"), {"goals": []}]:
            with self.assertRaises(ValidationError):
                ProposedPlan.model_validate(obj)

    def test_p1_33_reject_wrong_missing_ambiguous_and_truncated_keys(self):
        item = {"prompt": "2+2", "options": ["3", "4"]}
        for obj in [
            item, dict(item, correct_key="Z"), dict(item, correct_key="AB"),
            dict(item, correct_key="A", options=[{"key": "A", "label": "3"}, {"key": "a", "label": "4"}]),
            dict(item, correct_key="B", options=[None, "4"]),
        ]:
            self.assertIsNone(normalize_quiz_payload({"questions": [obj]}))

    def test_p1_33_only_valid_questions_reach_the_grader(self):
        item = {"prompt": "2+2", "options": ["3", "4"]}
        payload = normalize_quiz_payload({"questions": [item, dict(item, correct_key="b")]})
        self.assertEqual(len(payload["questions"]), 1)
        self.assertEqual(payload["questions"][0]["correct_key"], "B")
        self.assertEqual(payload["questions"][0]["index"], 1)
