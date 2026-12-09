"""Migration tests using a disposable schema in an explicitly local test DB."""
import os
import subprocess
import sys
from pathlib import Path
from uuid import uuid4

import pytest
from sqlalchemy import create_engine, inspect, text
from sqlalchemy.engine import make_url


@pytest.fixture
def isolated_schema():
    raw = os.environ.get("MIGRATION_TEST_DATABASE", "")
    if not raw:
        pytest.skip("MIGRATION_TEST_DATABASE is not configured")
    url = make_url(raw)
    if (url.get_backend_name() != "postgresql" or url.host != "127.0.0.1"
            or url.port != 5433 or url.username != "test_user"
            or url.database != "english_video_fresh_test"):
        pytest.fail("Migration tests require the dedicated local test database")
    engine = create_engine(url)
    schema = "migration_test_" + uuid4().hex
    with engine.begin() as conn:
        conn.execute(text(f'CREATE SCHEMA "{schema}"'))
    env = os.environ.copy()
    env.update(DATABASE_URL=raw, DIRECT_DATABASE_URL=raw, PGOPTIONS=f"-c search_path={schema}", PYTHONUTF8="1")
    try:
        yield engine, schema, env
    finally:
        with engine.begin() as conn:
            conn.execute(text(f'DROP SCHEMA "{schema}" CASCADE'))
        engine.dispose()


def alembic(env, *args):
    return subprocess.run([sys.executable, "-m", "alembic", *args],
                          cwd=Path(__file__).resolve().parents[1], env=env,
                          capture_output=True, text=True, encoding="utf-8", timeout=60)


def test_empty_database_upgrades_and_metadata_matches(isolated_schema):
    engine, schema, env = isolated_schema
    result = alembic(env, "upgrade", "head")
    assert result.returncode == 0, result.stderr
    tables = set(inspect(engine).get_table_names(schema=schema))
    assert {"users", "videos", "user_vocabulary", "lesson_practice_progress",
            "video_learning_items", "video_tags", "alembic_version"} <= tables
    result = alembic(env, "check")
    assert result.returncode == 0, result.stderr


def test_offline_sql_creates_fresh_schema(isolated_schema):
    engine, schema, env = isolated_schema
    result = alembic(env, "upgrade", "head", "--sql")
    assert result.returncode == 0, result.stderr
    with engine.connect() as conn:
        conn.exec_driver_sql(f'SET search_path TO "{schema}"')
        conn.connection.driver_connection.execute(result.stdout)
        conn.commit()
    tables = set(inspect(engine).get_table_names(schema=schema))
    assert {"users", "videos", "user_vocabulary", "lesson_practice_progress",
            "video_learning_items", "video_tags", "alembic_version"} <= tables
    result = alembic(env, "check")
    assert result.returncode == 0, result.stderr


def test_partial_existing_schema_is_not_changed(isolated_schema):
    engine, schema, env = isolated_schema
    with engine.begin() as conn:
        conn.execute(text(f'CREATE TABLE "{schema}".users (id integer PRIMARY KEY)'))
        conn.execute(text(f'INSERT INTO "{schema}".users (id) VALUES (123)'))
    result = alembic(env, "upgrade", "head")
    assert result.returncode != 0
    assert "Incomplete existing baseline" in result.stderr
    with engine.connect() as conn:
        assert conn.execute(text(f'SELECT id FROM "{schema}".users')).scalar_one() == 123


def test_unversioned_existing_baseline_preserves_data(isolated_schema):
    engine, schema, env = isolated_schema
    result = alembic(env, "upgrade", "7be83c428a58")
    assert result.returncode == 0, result.stderr
    with engine.begin() as conn:
        conn.execute(text(f'INSERT INTO "{schema}".users (email, password_hash) VALUES (:email, :password)'),
                     {"email": "existing@example.invalid", "password": "fixture"})
        conn.execute(text(f'DELETE FROM "{schema}".alembic_version'))
    result = alembic(env, "upgrade", "head")
    assert result.returncode == 0, result.stderr
    with engine.connect() as conn:
        user = conn.execute(text(f'SELECT email FROM "{schema}".users')).scalar_one()
        assert user == "existing@example.invalid"
