"""The SQLite recovery suite runs without an API server, model or credentials."""
import sqlite3
import tempfile
import unittest
from pathlib import Path
from types import SimpleNamespace

from app.services.rag_store import RagDocument, RagStore, StaleSnapshot, _DEFAULT_DB_PATH


def doc(doc_id: str, text: str = "first", **kwargs) -> RagDocument:
    return RagDocument(doc_id, "生物", "note", text, text, **kwargs)


class RagRecoveryTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.db_path = Path(directory.name) / "rag_index.db"
        self.settings = SimpleNamespace(embedding_base_url="", embedding_api_key="", embedding_model="test")
        self.store = RagStore(self.db_path, settings=self.settings)
        self.addCleanup(lambda: self.store.close())

    def replace(self, revision: int, *docs):
        return self.store.write_batch(
            list(docs), user_id="alpha", replace_prefix="hub:", replace_revision=revision,
        )

    def hits(self, text, owner="alpha", **scope):
        return {h.doc_id for h in self.store.search(text, user_id=owner, top_k=20, **scope)}

    def restart(self):
        self.store.close()
        self.store = RagStore(self.db_path, settings=self.settings)

    def test_p0_01_same_key_and_empty_snapshot_of_another_owner(self):
        self.replace(1, doc("hub:1", "apple", embedding=[1., 0.]))
        self.store.upsert_documents([doc("hub:1", "pear", embedding=[0., 1.])], user_id="beta")
        self.assertFalse(self.hits("apple", "beta", query_embedding=[1., 0.]))
        self.assertFalse(self.hits("pear", query_embedding=[0., 1.]))
        self.store.write_batch([], user_id="beta", replace_prefix="hub:", replace_revision=2)
        self.assertEqual(self.hits("apple"), {"hub:1"})
        self.assertFalse(self.hits("pear", "beta"))

    def test_p0_09_second_insert_failure_rolls_back_main_fts_and_revision(self):
        self.replace(1, doc("hub:1"), doc("hub:2"))
        self.store._conn.execute("""
            CREATE TRIGGER fail_second BEFORE INSERT ON rag_chunks
            WHEN NEW.doc_id = 'alpha::hub:4'
            BEGIN SELECT RAISE(ABORT, 'simulated disk failure'); END
        """)
        with self.assertRaises(sqlite3.IntegrityError):
            self.replace(2, doc("hub:3", "partial"), doc("hub:4", "last"))
        self.assertFalse(self.store._conn.in_transaction)
        self.assertEqual(self.hits("first"), {"hub:1", "hub:2"})
        self.assertFalse(self.hits("partial"))
        self.restart()
        self.assertEqual(self.hits("first"), {"hub:1", "hub:2"})
        self.assertEqual(self.replace(2, doc("hub:3", "recovered")), (1, 2))
        self.assertEqual(self.hits("recovered"), {"hub:3"})

    def test_p0_09_reject_delayed_and_unversioned_replacement_after_restart(self):
        self.replace(4, doc("hub:1", "current"))
        self.restart()
        for rev in [1, 4, None]:
            with self.assertRaises(StaleSnapshot):
                self.replace(rev)
        self.assertEqual(self.hits("current"), {"hub:1"})

    def test_p0_09_wrong_target_and_duplicate_ids_preserve_old_snapshot(self):
        self.replace(1, doc("hub:1"))
        with self.assertRaises(ValueError):
            self.replace(2, doc("unrelated"))
        with self.assertRaises(ValueError):
            self.replace(2, doc("hub:2"), doc("hub:2"))
        self.assertEqual(self.hits("first"), {"hub:1"})

    def test_p0_10_sqlite_contents_survive_api_restart_on_same_volume(self):
        self.replace(1, doc("hub:1"))
        self.store.upsert_documents([doc("transcript:1")], user_id="alpha")
        self.restart()
        self.assertEqual(self.hits("first"), {"hub:1", "transcript:1"})

    def test_p0_11_literal_unicode_percent_underscore_and_case(self):
        expected = {"组_1", "组Z1", "percent%1", "percentx1", "A:1", "a:1"}
        for owner in ["alpha", "beta"]:
            self.store.upsert_documents([doc(k) for k in expected], user_id=owner)
        for prefix in ("组_", "percent%", "A:"):
            self.assertEqual(self.store.delete_by_prefix(prefix, user_id="alpha"), 1)
        self.assertEqual(self.hits("first"), {"组Z1", "percentx1", "a:1"})
        self.assertEqual(self.hits("first", "beta"), expected)
        rows = self.store._conn.execute("SELECT count(*) FROM rag_chunks_fts").fetchone()[0]
        self.assertEqual(rows, len(expected) + 3)

    def test_qa_scope_and_exact_course_in_both_retrieval_paths(self):
        a = doc("one", scope_id="fall", embedding=[1., 0.])
        b = doc("two", scope_id="spring", embedding=[1., 0.])
        b.course_name = "分子生物"
        self.store.upsert_documents([a, b], user_id="alpha")
        for q in ("first", "missing"):
            self.assertEqual(self.hits(q, course_name="生物", query_embedding=[1., 0.]), {"one"})
            self.assertEqual(self.hits(q, scope_type="course", scope_id="spring", query_embedding=[1., 0.]), {"two"})

    def test_stale_vector_cannot_reenter_rankings_after_model_or_text_change(self):
        self.store.upsert_documents([doc("one", embedding=[1., 0.])], user_id="alpha")
        self.assertEqual(self.hits("absent", query_embedding=[1., 0.]), {"one"})
        self.settings.embedding_model = "different"
        self.assertFalse(self.hits("absent", query_embedding=[1., 0.]))
        self.settings.embedding_model = "test"
        self.store.upsert_documents([doc("one", "new")], user_id="alpha")
        self.assertFalse(self.hits("absent", query_embedding=[1., 0.]))


class DeploymentTest(unittest.TestCase):
    def test_p0_10_compose_persists_entire_sqlite_directory(self):
        root = Path(__file__).resolve().parents[1]
        manifest = (root / "docker-compose.yml").read_text()
        api = manifest.split("  api:\n", 1)[1].split("\n  worker:", 1)[0]
        workdir = next(line.split()[1] for line in (root / "Dockerfile").read_text().splitlines()
                       if line.startswith("WORKDIR "))
        data = _DEFAULT_DB_PATH.parent.relative_to(root).as_posix()
        self.assertIn(f"    volumes:\n      - ragdata:{workdir}/{data}\n", "\n".join(
            line for line in api.splitlines() if not line.strip().startswith("#")
        ))
        self.assertIn("  ragdata:", manifest.split("\nvolumes:\n")[1].splitlines())
