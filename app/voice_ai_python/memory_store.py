"""Lightweight SQLite long-term memory persisting preferences and recent turns."""
import sqlite3
import time
from typing import List, Tuple


class MemoryStore:
    def __init__(self, db_path: str) -> None:
        self.db_path = db_path
        self._init_schema()

    def _connect(self) -> sqlite3.Connection:
        conn = sqlite3.connect(self.db_path, timeout=10.0)
        conn.execute("PRAGMA journal_mode=WAL;")
        return conn

    def _init_schema(self) -> None:
        with self._connect() as conn:
            conn.execute(
                """
                CREATE TABLE IF NOT EXISTS conversations (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    role TEXT NOT NULL,
                    content TEXT NOT NULL,
                    created_at REAL NOT NULL
                )
                """
            )
            conn.execute(
                """
                CREATE TABLE IF NOT EXISTS preferences (
                    key TEXT PRIMARY KEY,
                    value TEXT NOT NULL,
                    updated_at REAL NOT NULL
                )
                """
            )

    def save_turn(self, role: str, content: str) -> None:
        clean = content.strip()
        if not clean:
            return
        with self._connect() as conn:
            conn.execute(
                "INSERT INTO conversations (role, content, created_at) VALUES (?, ?, ?)",
                (role, clean[:2000], time.time()),
            )

    def set_preference(self, key: str, value: str) -> None:
        with self._connect() as conn:
            conn.execute(
                """
                INSERT INTO preferences (key, value, updated_at)
                VALUES (?, ?, ?)
                ON CONFLICT(key) DO UPDATE SET value=excluded.value, updated_at=excluded.updated_at
                """,
                (key.strip(), value.strip(), time.time()),
            )

    def build_recap(self, max_turns: int = 8) -> str:
        with self._connect() as conn:
            prefs: List[Tuple[str, str]] = conn.execute(
                "SELECT key, value FROM preferences ORDER BY updated_at DESC LIMIT 10"
            ).fetchall()
            rows: List[Tuple[str, str]] = conn.execute(
                "SELECT role, content FROM conversations ORDER BY id DESC LIMIT ?",
                (max_turns,),
            ).fetchall()
        rows.reverse()
        lines: List[str] = []
        if prefs:
            lines.append("User preferences: " + "; ".join(f"{k}={v}" for k, v in prefs))
        for role, content in rows:
            lines.append(f"{role}: {content}")
        return "\n".join(lines)
