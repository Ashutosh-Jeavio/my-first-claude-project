"""Creates or refreshes the read-only login and prints its password, for a script to capture."""

import os
import re
import secrets
import sys
from datetime import datetime, timedelta, timezone
from pathlib import Path

from rag_eval.db import connect
from rag_eval.errors import InputError
from rag_eval.settings import require_env

ROLE = "rag_eval_reader"
LIFETIME = timedelta(hours=3)
GRANTS_PATH = Path(__file__).with_name("reader_grants.sql")


def create_reader(connection, password: str, valid_until: datetime) -> None:
    # PostgreSQL can't bind a password, so only this exact form reaches the statement.
    if not re.fullmatch(r"[0-9a-f]{64}", password):
        raise InputError("The generated password has an unexpected form")
    exists = connection.run("SELECT 1 FROM pg_roles WHERE rolname = :name", name=ROLE)
    verb = "ALTER" if exists else "CREATE"
    until = valid_until.astimezone(timezone.utc).isoformat(sep=" ", timespec="seconds")
    connection.run(f"{verb} ROLE {ROLE} LOGIN PASSWORD '{password}' VALID UNTIL '{until}'")
    for statement in _grants():
        connection.run(statement)


def _grants() -> list[str]:
    lines = GRANTS_PATH.read_text(encoding="utf-8").splitlines()
    sql = "\n".join(line for line in lines if not line.startswith("--"))
    return [statement.strip() for statement in sql.split(";") if statement.strip()]


def main() -> int:
    if sys.stdout.isatty():
        print("The password is for a script to capture, not for a terminal", file=sys.stderr)
        return 2
    try:
        env = require_env(os.environ, "PGVECTOR_URL", "PGVECTOR_USER", "PGVECTOR_PASSWORD")
        connection = connect(env["PGVECTOR_URL"], env["PGVECTOR_USER"], env["PGVECTOR_PASSWORD"])
        password = secrets.token_hex(32)
        create_reader(connection, password, datetime.now(timezone.utc) + LIFETIME)
        connection.close()
    except Exception as error:
        print(f"Couldn't create the reader login: {type(error).__name__}", file=sys.stderr)
        return 2
    print(password)
    return 0


if __name__ == "__main__":
    sys.exit(main())
