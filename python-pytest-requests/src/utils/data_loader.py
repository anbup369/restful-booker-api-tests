"""Helpers for loading JSON test data and schema files."""

from __future__ import annotations

import json
from pathlib import Path
from typing import Any

TESTS_DIR = Path(__file__).resolve().parents[2] / "tests"


def load_json_file(relative_path: str) -> Any:
    """Load and parse a JSON file relative to the tests/ directory."""
    file_path = TESTS_DIR / relative_path
    if not file_path.exists():
        raise FileNotFoundError(f"JSON file not found: {file_path}")
    return json.loads(file_path.read_text(encoding="utf-8"))
