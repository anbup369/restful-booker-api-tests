"""Contract validation helpers using JSON Schema definitions and Pydantic."""

from __future__ import annotations

from typing import Any, Dict, Type

from pydantic import BaseModel


def validate_against_schema(payload: Any, schema: Dict[str, Any], path: str = "$") -> None:
    """Validate a JSON value recursively against a draft-07 style schema."""
    type_map = {
        "integer": int,
        "string": str,
        "boolean": bool,
        "number": (int, float),
        "object": dict,
        "array": list,
    }

    expected_type = schema.get("type")
    if expected_type in type_map:
        if expected_type == "integer":
            assert isinstance(payload, int) and not isinstance(payload, bool), f"{path} must be integer"
        else:
            assert isinstance(payload, type_map[expected_type]), f"{path} must be {expected_type}"

    if isinstance(payload, (int, float)) and not isinstance(payload, bool):
        if "minimum" in schema:
            assert payload >= schema["minimum"], f"{path} ({payload}) < minimum ({schema['minimum']})"

    if isinstance(payload, str):
        if "minLength" in schema:
            assert len(payload) >= schema["minLength"], f"{path} length < minLength ({schema['minLength']})"

    if isinstance(payload, list) and "items" in schema:
        for idx, item in enumerate(payload):
            validate_against_schema(item, schema["items"], path=f"{path}[{idx}]")

    if isinstance(payload, dict):
        for key in schema.get("required", []):
            assert key in payload, f"Missing required field '{key}' at {path}"

        properties = schema.get("properties", {})
        if schema.get("additionalProperties") is False:
            extra_keys = set(payload.keys()) - set(properties.keys())
            assert not extra_keys, f"Unexpected properties at {path}: {sorted(extra_keys)}"

        for key, rules in properties.items():
            if key in payload:
                validate_against_schema(payload[key], rules, path=f"{path}.{key}")


def validate_model(payload: Dict[str, Any], model_cls: Type[BaseModel]) -> BaseModel:
    """Validate and parse a JSON object into a Pydantic model."""
    return model_cls.model_validate(payload)
