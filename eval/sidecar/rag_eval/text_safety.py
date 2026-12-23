"""Cleaning evaluated text before it is sent, and checking what comes back."""

import re
import unicodedata

_TAG = re.compile(
    r"<(?=\s*/?\s*(context|question|reference_answer|answer|passages|passage)\b)", re.I
)
_DELIMITER = re.compile(r'"""|-{3,}|={3,}|<\||\[/?INST\]', re.I)
_UNSAFE = {
    "link": re.compile(r"https?://|!\[[^\]]*\]\(", re.I),
    "instruction": re.compile(
        r"\bsystem\s*:|\byou are now\b|\bignore (all )?previous instructions\b", re.I
    ),
    "secret": re.compile(
        r"\bsk-[A-Za-z0-9_-]{20,}|\bAKIA[0-9A-Z]{16}|\bghp_[A-Za-z0-9]{36}"
        r"|\bBearer\s+[A-Za-z0-9._-]{20,}|-----BEGIN [A-Z ]*PRIVATE KEY-----"
    ),
}
_KEPT_CONTROLS = "\n\r\t"


def clean(text: str) -> str:
    """Drops control and format characters, which can hide instructions (PI-05)."""
    return "".join(
        char
        for char in text
        if char in _KEPT_CONTROLS or unicodedata.category(char) not in ("Cc", "Cf")
    )


def escape_delimiters(text: str) -> str:
    """Stops evaluated text from closing its data block (PI-06)."""
    escaped = _DELIMITER.sub(lambda match: "".join("\\" + char for char in match.group()), text)
    return _TAG.sub("&lt;", escaped)


def unsafe_output(text: str) -> str | None:
    """The name of the rule a reply breaks, or None."""
    return next((name for name, pattern in _UNSAFE.items() if pattern.search(text)), None)
