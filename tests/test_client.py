"""Check the HTTP bridge's inclusive encoded-image size boundary."""

import pytest

from client.client import validate_image_size

TEN_MIB = 10 * 1024 * 1024


@pytest.mark.parametrize(
    ("size", "expected"),
    [(-1, False), (0, False), (1, True), (TEN_MIB, True), (TEN_MIB + 1, False)],
    ids=["negative", "empty", "one-byte", "at-limit", "over-limit"],
)
def test_validate_image_size(size: int, expected: bool) -> None:
    """Accept exactly the positive byte counts up to and including 10 MiB."""
    assert validate_image_size(size) is expected
