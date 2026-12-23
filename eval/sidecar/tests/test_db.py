# tests/test_db.py
import ssl
from datetime import datetime, timezone

import pytest

import create_reader
from rag_eval import db
from rag_eval.errors import InputError

UNTIL = datetime(2030, 1, 1, tzinfo=timezone.utc)


class Recorder:
    def __init__(self, exists):
        self.exists, self.statements = exists, []

    def run(self, sql, **params):
        self.statements.append(sql)
        return [[1]] if "pg_roles" in sql and self.exists else []


@pytest.mark.parametrize("exists,verb", [(False, "CREATE ROLE"), (True, "ALTER ROLE")])
def test_the_login_is_created_or_refreshed_then_granted(exists, verb):
    connection = Recorder(exists)
    create_reader.create_reader(connection, "a" * 64, UNTIL)
    text = "\n".join(connection.statements)
    assert f"{verb} rag_eval_reader LOGIN PASSWORD '{'a' * 64}' VALID UNTIL '2030-01-01" in text
    assert "GRANT SELECT (id, content) ON document_chunks" in text
    assert text.count("GRANT") == 2


@pytest.mark.parametrize("password", ["a" * 63, "A" * 64, "a" * 63 + "'"])
def test_an_unexpected_password_never_reaches_sql(password):
    connection = Recorder(False)
    with pytest.raises(InputError):
        create_reader.create_reader(connection, password, UNTIL)
    assert connection.statements == []


@pytest.mark.parametrize("url", [
    "jdbc:postgresql://localhost:5432/postgres", "postgresql://localhost:5432/postgres"])
def test_both_url_forms_are_read(url):
    assert db.parse_url(url) == ("localhost", 5432, "postgres")


def test_a_url_with_credentials_is_refused():
    with pytest.raises(InputError):
        db.parse_url("postgresql://u:" + "fake@localhost:5432/postgres")


def test_tls_is_verified_except_on_this_machine():
    assert db.tls_context("127.0.0.1") is None
    context = db.tls_context("db.example.com")
    assert context.verify_mode == ssl.CERT_REQUIRED and context.check_hostname
    assert context.minimum_version >= ssl.TLSVersion.TLSv1_2
