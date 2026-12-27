"""Add agent_souls and agent_memories tables

Revision ID: 0002_soul_and_memory
Revises: 0001_initial_schema
Create Date: 2026-12-27
"""
from __future__ import annotations

from typing import Sequence, Union

from alembic import op
import sqlalchemy as sa
from pgvector.sqlalchemy import Vector
from sqlalchemy.dialects import postgresql

from app.core.config import get_settings

revision: str = "0002_soul_and_memory"
down_revision: Union[str, None] = "0001_initial_schema"
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None

EMBEDDING_DIM = get_settings().embedding_dim


def upgrade() -> None:
    op.create_table(
        "agent_souls",
        sa.Column("user_id", postgresql.UUID(as_uuid=True), sa.ForeignKey("users.id", ondelete="CASCADE"), primary_key=True),
        sa.Column("agent_name", sa.String(64), nullable=False, server_default="小研"),
        sa.Column("user_call_name", sa.String(64), nullable=False, server_default="你"),
        sa.Column("persona_preset", sa.String(32), nullable=False, server_default="warm_buddy"),
        sa.Column("custom_prompt", sa.Text(), nullable=False, server_default=""),
        sa.Column("proactivity_level", sa.String(24), nullable=False, server_default="balanced"),
        sa.Column("accepted_count", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("undone_count", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("dismissed_count", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("updated_at", sa.DateTime(timezone=True), server_default=sa.func.now()),
    )

    op.create_table(
        "agent_memories",
        sa.Column("id", postgresql.UUID(as_uuid=True), primary_key=True),
        sa.Column("user_id", postgresql.UUID(as_uuid=True), sa.ForeignKey("users.id", ondelete="CASCADE"), nullable=False),
        sa.Column("memory_type", sa.String(24), nullable=False, server_default="profile"),
        sa.Column("content", sa.Text(), nullable=False),
        sa.Column("source", sa.String(24), nullable=False, server_default="user"),
        sa.Column("confidence", sa.Float(), nullable=False, server_default="0.85"),
        sa.Column("hit_count", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("is_pinned", sa.Boolean(), nullable=False, server_default=sa.text("false")),
        sa.Column("is_user_edited", sa.Boolean(), nullable=False, server_default=sa.text("false")),
        sa.Column("embedding", Vector(EMBEDDING_DIM), nullable=True),
        sa.Column("embedding_model", sa.String(128), nullable=True),
        sa.Column("last_recalled_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("created_at", sa.DateTime(timezone=True), server_default=sa.func.now()),
    )
    op.create_index("ix_agent_memories_user_type", "agent_memories", ["user_id", "memory_type"])
    op.execute(
        "CREATE INDEX ix_agent_memories_embedding_hnsw "
        "ON agent_memories USING hnsw (embedding vector_cosine_ops) WITH (m = 16, ef_construction = 64)"
    )


def downgrade() -> None:
    op.drop_table("agent_memories")
    op.drop_table("agent_souls")
