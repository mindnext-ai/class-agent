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

    def test_p1_26_multibatch_atomic_commit_250_docs(self):
        self.replace(1, doc("hub:old", "legacy"))
        batch0 = [doc(f"hub:{i:03d}", f"topic_zero_{i}") for i in range(150)]
        batch1 = [doc(f"hub:{i:03d}", f"topic_one_{i}") for i in range(150, 250)]

        up0, del0, committed0 = self.store.stage_and_commit_batch(
            batch0,
            user_id="alpha",
            replace_prefix="hub:",
            replace_revision=2,
            batch_id="batch-250",
            batch_index=0,
            batch_total=2,
        )
        self.assertFalse(committed0)
        self.assertEqual((up0, del0), (0, 0))
        # Live index must remain completely untouched before the final batch commits.
        self.assertEqual(self.hits("legacy"), {"hub:old"})
        self.assertFalse(self.hits("topic_zero_0"))

        up1, del1, committed1 = self.store.stage_and_commit_batch(
            batch1,
            user_id="alpha",
            replace_prefix="hub:",
            replace_revision=2,
            batch_id="batch-250",
            batch_index=1,
            batch_total=2,
        )
        self.assertTrue(committed1)
        self.assertEqual((up1, del1), (250, 1))
        self.assertFalse(self.hits("legacy"))
        self.assertEqual(self.hits("topic_zero_0"), {"hub:000"})
        self.assertEqual(self.hits("topic_one_249"), {"hub:249"})
        self.assertEqual(self.store.stats(user_id="alpha")["document_count"], 250)
        staging_left = self.store._conn.execute("SELECT COUNT(*) FROM rag_staging").fetchone()[0]
        batch_meta_left = self.store._conn.execute("SELECT COUNT(*) FROM rag_staging_batches").fetchone()[0]
        self.assertEqual((staging_left, batch_meta_left), (0, 0))

    def test_p1_26_incomplete_multibatch_and_stale_revision_preserve_snapshot(self):
        self.replace(5, doc("hub:keep", "stable"))
        # Stale revision rejected even on first intermediate batch.
        with self.assertRaises(StaleSnapshot):
            self.store.stage_and_commit_batch(
                [doc("hub:stale", "stale")],
                user_id="alpha",
                replace_prefix="hub:",
                replace_revision=5,
                batch_id="stale-b",
                batch_index=0,
                batch_total=2,
            )
        # Missing intermediate batch_index=0 rejected on final batch.
        with self.assertRaises(ValueError):
            self.store.stage_and_commit_batch(
                [doc("hub:last", "orphan")],
                user_id="alpha",
                replace_prefix="hub:",
                replace_revision=6,
                batch_id="missing-b0",
                batch_index=1,
                batch_total=2,
            )
        self.restart()
        self.assertEqual(self.hits("stable"), {"hub:keep"})
        self.assertFalse(self.hits("orphan"))

    def test_p1_26_query_centered_excerpt_surfaces_deep_keyword(self):
        from app.api.v1.chat import _extract_relevant_excerpt

        prefix = "普通背景说明。" * 700  # ~4900 chars
        target = "拉格朗日中值定理要求函数在闭区间连续且在开区间可导。"
        suffix = "后续补充内容。" * 150
        full_text = prefix + target + suffix
        self.assertGreater(len(full_text), 5500)
        excerpt = _extract_relevant_excerpt(full_text, "请解释拉格朗日中值定理的条件", max_chars=1200)
        self.assertLessEqual(len(excerpt), 1202)  # allow up to 2 ellipsis chars
        self.assertIn("拉格朗日中值定理", excerpt)
        self.assertTrue(excerpt.startswith("…"))
        self.assertTrue(excerpt.endswith("…"))

    def test_p1_28_search_releases_lock_and_close_cleans_http_client(self):
        self.store.upsert_documents([doc("vec:1", "vector", embedding=[1.0, 0.0])], user_id="alpha")
        self.assertEqual(self.hits("absent", query_embedding=[1.0, 0.0]), {"vec:1"})
        closed = {"called": False}

        class DummyClient:
            def close(self):
                closed["called"] = True

        self.store._http_client = DummyClient()
        self.store.close()
        self.assertTrue(closed["called"])
        self.assertIsNone(self.store._http_client)
        # Re-open so tearDown cleanup remains clean.
        self.store = RagStore(self.db_path, settings=self.settings)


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
