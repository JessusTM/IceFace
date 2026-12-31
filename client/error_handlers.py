"""Provides error handlers that convert HTTP and ZeroC Ice exceptions into JSON
responses with appropriate HTTP status codes, allowing the web interface to
display clear error messages without exposing internal application errors.
"""

import logging

import Ice
import IceFace
from fastapi import FastAPI, Request
from fastapi.responses import JSONResponse
from starlette.exceptions import HTTPException


def handle_http_error(
    request: Request,
    error: HTTPException,
) -> JSONResponse:
    """Return HTTP errors using the JSON format expected by the web interface."""
    response = JSONResponse(
        status_code=error.status_code,
        content={"error": str(error.detail)},
    )
    return response


def handle_invalid_image(
    request: Request,
    error: IceFace.InvalidImage,
) -> JSONResponse:
    """Return the message provided by the remote server when it rejects an image."""
    response = JSONResponse(
        status_code=400,
        content={"error": error.message},
    )
    return response


def handle_connection_error(
    request: Request,
    error: Ice.LocalException,
) -> JSONResponse:
    """Inform the user that the remote Ice server could not be reached or did not respond."""
    response = JSONResponse(
        status_code=503,
        content={
            "error": "El servidor Ice no respondió. Revisa la conexión y vuelve a intentar."
        },
    )
    return response


def handle_internal_error(
    request: Request,
    error: Exception,
) -> JSONResponse:
    """Log unexpected errors and return a generic message without exposing internal details."""
    logging.exception("Error inesperado al procesar la solicitud.", exc_info=error)

    response = JSONResponse(
        status_code=500,
        content={"error": "No se pudo completar la solicitud."},
    )
    return response


def register_error_handlers(app: FastAPI) -> None:
    """Register the functions that FastAPI uses to handle application errors."""
    app.add_exception_handler(HTTPException, handle_http_error)
    app.add_exception_handler(IceFace.InvalidImage, handle_invalid_image)

    # Connection failures and timeouts share the same HTTP response.
    connection_errors = (
        Ice.TimeoutException,
        Ice.SocketException,
        Ice.CloseConnectionException,
        Ice.ConnectionAbortedException,
        Ice.ConnectionClosedException,
    )

    for error_type in connection_errors:
        app.add_exception_handler(error_type, handle_connection_error)

    app.add_exception_handler(Exception, handle_internal_error)
