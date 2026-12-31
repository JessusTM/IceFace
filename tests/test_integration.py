"""Exercise the running HTTP bridge and real Ice/OpenCV server end to end."""

import base64
import json
import os
from contextlib import closing
from http.client import HTTPConnection, parse_headers
from io import BytesIO
from pathlib import Path
from urllib.error import HTTPError
from urllib.request import Request, urlopen

import pytest
from PIL import Image

IMAGE_DIR = Path(__file__).resolve().parent / "images"
MODES = ("detect", "blur", "pixelate", "extract")
TEN_MIB = 10 * 1024 * 1024


def post_image(mode: str, data: bytes) -> tuple[int, dict[str, object]]:
    """Send raw image bytes and read the JSON body for successful or failed requests."""
    port = os.environ.get("HTTP_PORT", "8765")
    request = Request(
        f"http://127.0.0.1:{port}/{mode}",
        data=data,
        headers={"Content-Type": "application/octet-stream"},
        method="POST",
    )
    try:
        response = urlopen(request, timeout=35)
    except HTTPError as error:
        response = error
    with response:
        assert response.headers.get_content_type() == "application/json"
        payload = json.load(response)
        assert isinstance(payload, dict)
        return response.status, payload


def process_image(
    mode: str, data: bytes, face_count: int, input_size: tuple[int, int]
) -> list[Image.Image]:
    """Check the success contract and return fully decoded RGB JPEG outputs."""
    status, payload = post_image(mode, data)
    assert status == 200, payload
    assert payload.keys() == {"images", "faceCount", "timeMs"}
    assert type(payload["faceCount"]) is int and payload["faceCount"] == face_count
    elapsed = payload["timeMs"]
    assert type(elapsed) is int and elapsed >= 0
    images = payload["images"]
    assert isinstance(images, list)
    assert len(images) == (face_count if mode == "extract" else 1)

    decoded = []
    for encoded in images:
        assert isinstance(encoded, str)
        jpeg = base64.b64decode(encoded, validate=True)
        with Image.open(BytesIO(jpeg)) as image:
            assert image.format == "JPEG"
            if mode == "extract":
                width, height = image.size
                assert 30 <= width < input_size[0]
                assert 30 <= height < input_size[1]
            else:
                assert image.size == input_size
            decoded.append(image.convert("RGB"))
    return decoded


def assert_rejected(mode: str, data: bytes, message: str) -> None:
    """Require a client error with JSON that identifies the expected cause."""
    status, payload = post_image(mode, data)
    assert_client_error(status, payload, message)


def assert_client_error(status: int, payload: dict[str, object], message: str) -> None:
    """Check the status, error response shape, and distinctive message."""
    assert status == 400, payload
    assert payload.keys() == {"error"}
    error = payload["error"]
    assert isinstance(error, str)
    assert message in error


def encode_png(image: Image.Image, *, compress_level: int = 6) -> bytes:
    """Encode a Pillow image as a valid PNG at the selected compression level."""
    buffer = BytesIO()
    image.save(buffer, format="PNG", compress_level=compress_level)
    return buffer.getvalue()


@pytest.mark.parametrize("mode", MODES)
@pytest.mark.parametrize(
    ("filename", "face_count"),
    [("single_face.jpg", 1), ("multiple_faces.jpg", 2), ("no_faces.jpg", 0)],
)
def test_process_valid_image(mode: str, filename: str, face_count: int) -> None:
    """Run each mode on independently labeled one-, two-, and zero-face JPEGs."""
    data = (IMAGE_DIR / filename).read_bytes()
    with Image.open(BytesIO(data)) as image:
        process_image(mode, data, face_count, image.size)


def test_accept_png_image() -> None:
    """Accept a valid PNG of the known single face and return a full-size JPEG."""
    with Image.open(IMAGE_DIR / "single_face.jpg") as image:
        process_image("detect", encode_png(image), 1, image.size)


@pytest.mark.parametrize(
    ("case", "message"),
    [("damaged", "JPG o PNG válido"), ("empty", "hasta 10 MB")],
)
def test_reject_invalid_image(case: str, message: str) -> None:
    """Reject an empty upload or an early JPEG end marker midway through the scan."""
    data = b""
    if case == "damaged":
        original = (IMAGE_DIR / "single_face.jpg").read_bytes()
        # This exact cut removes about half the fixture's entropy scan, not its header.
        data = original[:12_658] + b"\xff\xd9"
    assert_rejected("detect", data, message)


def test_reject_oversized_file() -> None:
    """Return the size error to both preflight and eager-upload clients."""
    size = (2000, 2000)
    data = encode_png(Image.new("RGB", size), compress_level=0)
    assert len(data) > TEN_MIB
    with Image.open(BytesIO(data)) as image:
        assert image.size == size and image.format == "PNG"
        image.load()

    port = int(os.environ.get("HTTP_PORT", "8765"))
    with closing(HTTPConnection("127.0.0.1", port, timeout=5)) as connection:
        # Wait for the size response instead of writing into a connection being closed.
        connection.putrequest("POST", "/detect")
        connection.putheader("Content-Type", "image/png")
        connection.putheader("Content-Length", str(len(data)))
        connection.putheader("Expect", "100-continue")
        connection.endheaders()
        assert connection.sock is not None
        with connection.sock.makefile("rb") as response:
            # HTTPResponse would skip an interim 100; check the first wire status.
            status_line = response.readline(4096)
            parts = status_line.split(maxsplit=2)
            assert len(parts) >= 2 and parts[0].startswith(b"HTTP/"), status_line
            assert parts[1] == b"400", status_line
            headers = parse_headers(response)
            assert headers.get_content_type() == "application/json"
            length = int(headers["Content-Length"])
            body = response.read(length)
            assert len(body) == length
            assert_client_error(int(parts[1]), json.loads(body), "hasta 10 MB")

    assert_rejected("detect", data, "hasta 10 MB")


def test_reject_excessive_dimensions() -> None:
    """Reject a decodable PNG over the pixel limit but under the byte limit."""
    size = (4000, 4001)
    data = encode_png(Image.new("L", size))
    assert 0 < len(data) < TEN_MIB
    with Image.open(BytesIO(data)) as image:
        assert image.size == size and image.format == "PNG"
        image.load()
    assert_rejected("detect", data, "16 megapíxeles")


def test_reject_unknown_mode() -> None:
    """Reject an unknown operation even when the uploaded JPEG is valid."""
    assert_rejected("unknown", (IMAGE_DIR / "single_face.jpg").read_bytes(), "Operación desconocida")


def test_modes_produce_different_images() -> None:
    """Distinguish all four effects by decoded pixels and shape, not JPEG encoding."""
    data = (IMAGE_DIR / "single_face.jpg").read_bytes()
    with Image.open(BytesIO(data)) as original:
        size = original.size
    outputs = [process_image(mode, data, 1, size)[0] for mode in MODES]
    assert len({(image.size, image.tobytes()) for image in outputs}) == len(MODES)
