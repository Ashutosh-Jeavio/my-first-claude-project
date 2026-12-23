"""Settings from config.toml and the environment."""

import tomllib
from collections.abc import Mapping
from pathlib import Path
from typing import Literal

from pydantic import BaseModel, ConfigDict, Field, ValidationError

from rag_eval.errors import InputError

CONFIG_PATH = Path(__file__).resolve().parents[1] / "config.toml"


class _Table(BaseModel):
    model_config = ConfigDict(extra="forbid")


class Judge(_Table):
    model: str = Field(min_length=1)
    effort: Literal["low", "medium", "high", "xhigh", "max"]


class Gate(_Table):
    faithfulness_min: float = Field(ge=0, le=1)
    context_precision_min: float = Field(ge=0, le=1)
    unscored_max_ratio: float = Field(ge=0, le=1)


class ProductionTarget(_Table):
    faithfulness_min: float = Field(ge=0, le=1)
    context_precision_min: float = Field(ge=0, le=1)


class Limits(_Table):
    max_request_chars: int = Field(ge=1)
    max_reply_tokens: int = Field(ge=1)
    max_requests_per_run: int = Field(ge=1)


class Scoring(_Table):
    concurrency: int = Field(ge=1)


class Config(_Table):
    judge: Judge
    gate: Gate
    production_target: ProductionTarget
    limits: Limits
    scoring: Scoring


def load_config(path: Path = CONFIG_PATH) -> Config:
    try:
        return Config.model_validate(tomllib.loads(path.read_text(encoding="utf-8")))
    except ValidationError as error:
        field = ".".join(str(part) for part in error.errors()[0]["loc"])
        raise InputError(f"Bad setting in config.toml: {field}") from None
    except (OSError, ValueError) as error:
        raise InputError("config.toml can't be read") from error


def require_env(environ: Mapping[str, str], *names: str) -> dict[str, str]:
    missing = [name for name in names if not environ.get(name, "").strip()]
    if missing:
        raise InputError("Set " + ", ".join(missing))
    return {name: environ[name].strip() for name in names}
