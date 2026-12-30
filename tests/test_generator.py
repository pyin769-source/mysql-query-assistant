import json
import unittest

from mysql_query_assistant.generator import generate_query


SCHEMA = {
    "tables": [
        {"name": "orders", "columns": ["id", "created_at", "total"]},
    ]
}


class GeneratorTests(unittest.TestCase):
    def setUp(self):
        self.prompts = []

    def llm(self, response):
        def fake(system_prompt, user_prompt):
            self.prompts.append((system_prompt, user_prompt))
            return json.dumps(response)

        return fake

    def test_runtime_skill_and_supplied_schema_reach_provider(self):
        response = {
            "status": "draft",
            "sql": "SELECT id, created_at FROM orders ORDER BY created_at DESC LIMIT 5;",
            "explanation": "Returns the most recent five orders.",
            "assumptions": [],
        }
        result = generate_query(
            "Show the five most recent orders",
            SCHEMA,
            llm_client=self.llm(response),
        )

        self.assertEqual(result["status"], "draft")
        system_prompt, user_prompt = self.prompts[0]
        self.assertIn("MySQL 8.0", system_prompt)
        self.assertIn("read-only `SELECT`", system_prompt)
        self.assertIn("orders", user_prompt)
        self.assertIn("created_at", user_prompt)
        self.assertIn("LIMIT 5", result["sql"])

    def test_natural_date_phrase_is_not_mistaken_for_an_unknown_table(self):
        response = {
            "status": "draft",
            "sql": "SELECT id FROM orders WHERE created_at >= '2025-01-01' LIMIT 5;",
            "explanation": "Returns matching orders.",
            "assumptions": [],
        }
        result = generate_query(
            "Show orders from last year",
            SCHEMA,
            llm_client=self.llm(response),
        )

        self.assertEqual(result["status"], "draft")

    def test_missing_people_and_last_name_returns_clarification_without_llm(self):
        result = generate_query(
            "Show last_name from people",
            SCHEMA,
            llm_client=self.llm(
                {"status": "draft", "sql": "SELECT 1", "explanation": "", "assumptions": []}
            ),
        )

        self.assertEqual(result["status"], "clarification")
        self.assertIsNone(result["sql"])
        self.assertIn("people", result["clarification"])
        self.assertIn("last_name", result["clarification"])
        self.assertEqual(self.prompts, [])

    def test_hallucinated_table_and_column_are_not_returned(self):
        responses = [
            "SELECT id FROM people;",
            "SELECT last_name FROM orders;",
        ]
        for sql in responses:
            with self.subTest(sql=sql):
                result = generate_query(
                    "Show all orders",
                    SCHEMA,
                    llm_client=self.llm(
                        {
                            "status": "draft",
                            "sql": sql,
                            "explanation": "A draft.",
                            "assumptions": [],
                        }
                    ),
                )
                self.assertEqual(result["status"], "clarification")
                self.assertIsNone(result["sql"])

    def test_qualified_column_must_belong_to_its_referenced_table(self):
        schema = {
            "tables": [
                {"name": "orders", "columns": ["id"]},
                {"name": "people", "columns": ["last_name"]},
            ]
        }
        result = generate_query(
            "Show all order ids",
            schema,
            llm_client=self.llm(
                {
                    "status": "draft",
                    "sql": "SELECT orders.last_name FROM orders;",
                    "explanation": "A draft.",
                    "assumptions": [],
                }
            ),
        )

        self.assertEqual(result["status"], "clarification")
        self.assertIsNone(result["sql"])

    def test_unqualified_column_must_belong_to_a_referenced_table(self):
        schema = {
            "tables": [
                {"name": "orders", "columns": ["id"]},
                {"name": "people", "columns": ["last_name"]},
            ]
        }
        result = generate_query(
            "Show all order ids",
            schema,
            llm_client=self.llm(
                {
                    "status": "draft",
                    "sql": "SELECT last_name FROM orders;",
                    "explanation": "A draft.",
                    "assumptions": [],
                }
            ),
        )

        self.assertEqual(result["status"], "clarification")
        self.assertIsNone(result["sql"])

    def test_non_select_or_multiple_statements_are_not_returned(self):
        for sql in ("DELETE FROM orders;", "SELECT id FROM orders; DROP TABLE orders;"):
            with self.subTest(sql=sql):
                result = generate_query(
                    "Show all order ids",
                    SCHEMA,
                    llm_client=self.llm(
                        {
                            "status": "draft",
                            "sql": sql,
                            "explanation": "A draft.",
                            "assumptions": [],
                        }
                    ),
                )
                self.assertEqual(result["status"], "clarification")
                self.assertIsNone(result["sql"])


if __name__ == "__main__":
    unittest.main()
