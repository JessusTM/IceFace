# IceFace academic refactor

**Status: Ready**

Preserve the original browser → Python HTTP bridge → C++ Ice/OpenCV workflow and face-processing behavior. The revised names, validation, and configuration below are intentional contract changes.

## Image processing

- Accept only decodable JPEG or PNG inputs, with inclusive limits of 10 MiB of encoded data and 16,000,000 decoded pixels. Reject empty, damaged, unsupported, or over-limit images, including JPEGs that a decoder can recover only by tolerating damaged data.
- Keep the original frontal-face Haar cascade, grayscale conversion, histogram equalization, and detection settings (scale factor 1.1, five neighbors, flags 0, minimum 30 × 30). `detect` draws the original green rectangles; `blur` applies the original Gaussian blur to each face (sigma = face width / 10); `pixelate` reduces each face to 9 × 9 with area interpolation and scales it back with nearest-neighbor interpolation; `extract` returns the face crops.
- Return one full-image JPEG for each mode except `extract`, which returns one JPEG per detection and an empty list when there are none. Report the detection count in every mode.
- Serialize server-side image processing. Report elapsed server processing in integer milliseconds, starting after the lock is acquired and including JPEG encoding, but excluding lock wait and network time.

## Interfaces and configuration

- `slice/Detector.ice` is the shared contract. Use the English names `Image`, `Images`, `Mode` (`detect`, `blur`, `pixelate`, `extract`), `Result` (`images`, `faceCount`, `timeMs`), `InvalidImage` (`message`), and `Detector.process`. Keep the Ice identity `detector`.
- The Python HTTP bridge binds only to loopback. Serve `GET /`, `/styles.css`, and `/app.js`. Accept raw image bytes on `POST /detect`, `/blur`, `/pixelate`, and `/extract`. Return JSON with `images` (Base64-encoded JPEG strings), `faceCount`, and `timeMs` on success. Return a JSON `error` for invalid input or an unknown POST operation (400), an unknown GET route (404), Ice unavailability or timeout (503), and unexpected internal failures (500).
- Reject an invalid or over-limit declared upload length before accepting the image, without waiting for the body or sending `100 Continue`. A bounded connection cleanup after the final response may discard already-sent bytes; it never forwards them to Ice.
- Reuse the Ice proxy across requests. A request can succeed after the server becomes available again without restarting the HTTP bridge. Set the invocation timeout to 30 seconds and `Ice.MessageSizeMax` to `32768` on both Ice peers.
- `SERVER_HOST` defaults to `127.0.0.1` and is used as both the C++ listener address and the bridge's Ice destination. `SERVER_PORT` defaults to `10000`; `HTTP_PORT` defaults to `8765`.

## Build, browser, and acceptance

- Use C++17 and CMake with the Ice CONFIG package and `slice2cpp_generate`. Require Ice exactly 3.8.3, precompiled OpenCV 4.6 or newer within 4.x, precompiled libjpeg for strict JPEG validation, and Python 3.12 for the bridge.
- Preserve the Spanish visual design and browser workflow: choose and preview a photo, select a mode, process it, view the count and timing, preview and download JPEG results, and see feedback for errors or no crops. Automatic browser launch must not block the HTTP bridge.
- Maintain 24 automated QA cases in total, including invalid inputs and successful images with known expected face counts and appropriately licensed assets. Verify mode outputs and no-face behavior, validation at and beyond the limits, HTTP error handling and Ice recovery, and the unchanged browser workflow.
- Use `README.md` for setup and local and two-machine operation on a trusted network. Warn against Internet exposure. Preserve author credits and academic materials.

**Verification:** On Pop!_OS 24.04 with Ice 3.8.3 and OpenCV 4.6, the build succeeded and all 24 automated cases passed (5 unit, 19 live integration, 0 skipped). Additional checks covered HTTP 500, nonblocking browser launch, and Ice recovery (503 → 200). The interactive browser workflow, macOS, and ZeroTier remain unverified.
