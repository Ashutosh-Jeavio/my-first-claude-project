"""Connecting to PostgreSQL, with verified TLS unless the database is on this machine."""

import ssl
from urllib.parse import urlsplit

import pg8000.native

from rag_eval.errors import InputError

LOOPBACK_HOSTS = frozenset({"localhost", "127.0.0.1", "::1"})
DEFAULT_PORT = 5432
CONNECT_TIMEOUT_SECONDS = 30


def parse_url(url: str) -> tuple[str, int, str]:
    parts = urlsplit(url.removeprefix("jdbc:"))
    try:
        host, port = parts.hostname, parts.port or DEFAULT_PORT
    except ValueError as error:
        raise InputError("The database URL has a bad port") from error
    database = parts.path.removeprefix("/")
    if parts.scheme != "postgresql" or not host or not database:
        raise InputError("The database URL must be postgresql://host:port/database")
    if parts.username or parts.password or parts.query:
        # Parameters such as user= or sslmode= would be silently ignored.
        raise InputError("The database URL must not carry credentials or parameters")
    return host, port, database


def tls_context(host: str) -> ssl.SSLContext | None:
    if host in LOOPBACK_HOSTS:
        return None
    context = ssl.create_default_context()
    context.minimum_version = ssl.TLSVersion.TLSv1_2
    return context


def connect(url: str, user: str, password: str) -> pg8000.native.Connection:
    host, port, database = parse_url(url)
    try:
        return pg8000.native.Connection(
            user,
            host=host,
            port=port,
            database=database,
            password=password,
            ssl_context=tls_context(host),
            timeout=CONNECT_TIMEOUT_SECONDS,
        )
    except Exception as error:  # pg8000 and socket errors can carry connection details
        raise InputError("The database isn't reachable") from error
