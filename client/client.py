"""Serves the IceFace web interface and connects its HTTP requests to the remote Ice server."""

import base64
import ipaddress
import os
from pathlib import Path

import Ice
import IceFace
import uvicorn
from fastapi import FastAPI, HTTPException, Request
from fastapi.responses import FileResponse
from starlette.concurrency import run_in_threadpool

from client import error_handlers, ice_client

# -------------------- Web configuration --------------------

HTTP_HOST = "127.0.0.1"
WEB_DIR = Path(__file__).resolve().parent / "web"

WEB_FILES = {
    "": "index.html",
    "styles.css": "styles.css",
    "app.js": "app.js",
}

OPERATIONS = ("detect", "blur", "pixelate", "extract")

# -------------------- Image upload --------------------

MAX_IMAGE_BYTES = 10 * 1024 * 1024
SIZE_ERROR = "Selecciona una imagen de hasta 10 MB."

app = FastAPI(openapi_url=None)
error_handlers.register_error_handlers(app)


# -------------------- Validators --------------------


def validate_image_size(size: int) -> bool:
    """Check that the image is not empty and does not exceed the maximum upload size."""
    valid_size = 0 < size <= MAX_IMAGE_BYTES
    return valid_size


def _validate_upload(request: Request) -> int:
    """Check the declared image size before reading the uploaded data."""
    lengths = request.headers.getlist("content-length")

    # Require exactly one declared size and reject transfers without a known total size.
    if len(lengths) != 1 or "transfer-encoding" in request.headers:
        raise HTTPException(status_code=400, detail=SIZE_ERROR)

    # Remove leading zeros before checking and converting the declared size.
    digits = lengths[0].lstrip("0")
    valid_digits = digits.isascii() and digits.isdecimal()

    if not valid_digits or len(digits) > len(str(MAX_IMAGE_BYTES)):
        raise HTTPException(status_code=400, detail=SIZE_ERROR)

    size = int(digits)

    if not validate_image_size(size):
        raise HTTPException(status_code=400, detail=SIZE_ERROR)
    return size


def _validate_server_host(host: str) -> None:
    """Check that the remote Ice server address is a valid IP address without a zone identifier."""
    try:
        ipaddress.ip_address(host)

        if "%" in host:
            raise ValueError
    except ValueError:
        raise ValueError("SERVER_HOST debe ser una dirección IP válida.")


def read_port(name: str, default: str) -> int:
    """Read and validate the configured port of the Ice server or local HTTP client."""
    text = os.getenv(name, default)

    # Remove leading zeros to check the actual numeric value of the port.
    digits = text.lstrip("0")
    valid_digits = digits.isascii() and digits.isdecimal()

    message = f"{name} debe ser un puerto del 1 al 65535."

    # A valid TCP port contains at most five decimal digits.
    if not valid_digits or len(digits) > 5:
        raise ValueError(message)

    port = int(digits)

    if not 1 <= port <= 65_535:
        raise ValueError(message)
    return port


# -------------------- Image processing --------------------


async def read_uploaded_image(request: Request) -> bytes:
    """Read the uploaded image after validating its declared size and check that all bytes were received."""
    declared_size = _validate_upload(request)
    image = await request.body()

    if len(image) != declared_size:
        raise HTTPException(
            status_code=400,
            detail="No se recibió la imagen completa.",
        )
    return image


def encode_result(result: IceFace.Result) -> dict[str, object]:
    """Convert JPEG bytes to Base64 text so the images can be included in a JSON response."""
    images = []

    for image in result.images:
        encoded_image = base64.b64encode(image).decode("ascii")
        images.append(encoded_image)

    response = {
        "images": images,
        "faceCount": result.faceCount,
        "timeMs": result.timeMs,
    }
    return response


# -------------------- HTTP routes --------------------


@app.get("/{file_path:path}")
def serve_web_file(file_path: str) -> FileResponse:
    """Serve a predefined web file using the path requested by the browser."""
    filename = WEB_FILES.get(file_path)

    if filename is None:
        raise HTTPException(status_code=404, detail="Ruta desconocida.")

    response = FileResponse(WEB_DIR / filename)
    return response


@app.post("/{operation}")
async def process_request(request: Request, operation: str) -> dict[str, object]:
    """Receive an image, request its processing from the remote server and return the result."""
    if operation not in OPERATIONS:
        raise HTTPException(status_code=400, detail="Operación desconocida.")

    image = await read_uploaded_image(request)
    proxy = request.app.state.proxy

    # Ice waits synchronously for the remote server's response.
    # Run the call in a separate thread so FastAPI can continue handling other requests.
    result = await run_in_threadpool(
        ice_client.process_image,
        proxy,
        image,
        operation,
    )

    response = encode_result(result)
    return response


# -------------------- Application startup --------------------


def configure_ice(communicator: Ice.Communicator) -> None:
    """Read the server connection settings and create a shared proxy for HTTP requests."""
    host = os.getenv("SERVER_HOST", HTTP_HOST)
    _validate_server_host(host)

    port = read_port("SERVER_PORT", "10000")
    app.state.proxy = ice_client.create_proxy(communicator, host, port)


def start_web_server() -> None:
    """Start the local HTTP server that provides access to the IceFace web interface."""
    port = read_port("HTTP_PORT", "8765")

    print(f"Abre http://{HTTP_HOST}:{port}", flush=True)
    uvicorn.run(app, host=HTTP_HOST, port=port)


def main() -> None:
    """Initialize Ice, start the HTTP server and release the communicator when the application stops."""
    communicator = ice_client.initialize_communicator()

    try:
        configure_ice(communicator)
        start_web_server()
    finally:
        communicator.destroy()


if __name__ == "__main__":
    main()
