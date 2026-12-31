"""Manages the communication between the Python client and the remote Ice server."""

import Ice
import IceFace


def initialize_communicator() -> Ice.Communicator:
    """Initialize Ice with the message size limit required to exchange images."""
    communicator = Ice.initialize(["--Ice.MessageSizeMax=32768"])
    return communicator


def create_proxy(
    communicator: Ice.Communicator,
    host: str,
    port: int,
) -> IceFace.DetectorPrx:
    """Create a proxy that allows the client to call the remote detector."""
    endpoint = f'detector:tcp -h "{host}" -p {port}'

    proxy = IceFace.DetectorPrx(communicator, endpoint)
    configured_proxy = proxy.ice_invocationTimeout(30_000)
    return configured_proxy


def process_image(
    proxy: IceFace.DetectorPrx,
    image: bytes,
    operation: str,
) -> IceFace.Result:
    """Send the image and selected operation to the remote server and obtain its result."""
    mode = getattr(IceFace.Mode, operation)
    result = proxy.process(image, mode)
    return result
