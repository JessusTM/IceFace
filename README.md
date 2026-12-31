<h1 align="center">IceFace</h1>
<p align="center"><em>Distributed face detection and image processing with ZeroC Ice.</em></p>

<p align="center">
  <a href="https://github.com/zeroc-ice/ice/releases/tag/v3.8.3"><img src="https://img.shields.io/badge/ZeroC_Ice-3.8.3-0078D4?style=for-the-badge" alt="ZeroC Ice 3.8.3"></a>
  <a href="https://www.python.org/downloads/"><img src="https://img.shields.io/badge/Python-3.12-3776AB?style=for-the-badge&amp;logo=python&amp;logoColor=white" alt="Python 3.12"></a>
  <a href="https://opencv.org/releases/"><img src="https://img.shields.io/badge/OpenCV-4.6%2B-5C3EE8?style=for-the-badge&amp;logo=opencv&amp;logoColor=white" alt="OpenCV 4.6 or newer, within 4.x"></a>
  <a href="https://cmake.org/download/"><img src="https://img.shields.io/badge/CMake-3.21%2B-064F8C?style=for-the-badge&amp;logo=cmake&amp;logoColor=white" alt="CMake 3.21 or newer"></a>
  <a href="https://isocpp.org/std/status"><img src="https://img.shields.io/badge/C%2B%2B-17-00599C?style=for-the-badge&amp;logo=cplusplus&amp;logoColor=white" alt="C++17"></a>
</p>

<p align="center">
  <a href="#overview">Overview</a> · <a href="#capabilities">Capabilities</a> ·
  <a href="#architecture">Architecture</a> · <a href="#getting-started">Getting Started</a> ·
  <a href="#testing">Testing</a> · <a href="#limitations">Limitations</a> ·
  <a href="#authors">Authors</a> · <a href="#acknowledgments">Acknowledgments</a>
</p>

---

## Overview

IceFace is an academic distributed-systems prototype. Select and preview a photo in the Spanish-language browser UI, apply a face effect, and download the resulting JPEGs. The UI also shows the detected face count and server processing time.

---

## Capabilities

| Mode | Output |
| --- | --- |
| Detect | One full-size JPEG with green rectangles around detected faces. |
| Blur | One full-size JPEG with Gaussian blur applied to the detected faces. |
| Pixelate | One full-size JPEG with detected faces pixelated on a 9 × 9 grid. |
| Extract | One JPEG crop per detected face, or no images if no faces were detected. |

Input must be a nonempty, decodable JPEG or PNG, no larger than **10 MiB (10,485,760 bytes)** or **16,000,000 pixels**. Both limits are inclusive.

---

## Architecture

```mermaid
flowchart LR
    Browser["Browser (Spanish UI)"] -->|Raw JPEG or PNG over loopback HTTP| Bridge["Python HTTP bridge"]
    Bridge -->|Detector.process| Ice["ZeroC Ice (TCP)"]
    Ice --> Server["C++ server / OpenCV"]
```

The [Slice contract](slice/Detector.ice) is shared by the C++ server and Python bridge. The bridge returns the resulting JPEGs as Base64 strings in JSON. The server serializes image processing because requests share one Haar classifier. The reported milliseconds cover server processing through JPEG encoding; they exclude lock wait and network time.

Clients built against the original prototype's Slice are not compatible; update them to use the current contract.

- [`server/`](server/) — CMake project, C++ detector, and Haar model.
- [`client/`](client/) — Python HTTP bridge and Spanish browser UI in `web/`.
- [`slice/`](slice/) — shared Ice interface and data types.
- [`specs/`](specs/) and [`tests/`](tests/) — behavior contract, pytest cases, and image fixtures.

---

## Getting Started

Run the commands from the project root. The supported build uses CMake 3.21+, a C++17 compiler, Ice **3.8.3**, prebuilt OpenCV **4.x (4.6 or later)**, prebuilt libjpeg for strict JPEG validation, and Python **3.12**. Installing packages requires Internet access; running locally does not.

### Ubuntu or Pop!_OS 24.04 (preferred)

Use the official [ZeroC APT repository](https://zeroc.com/ice/downloads), not the distribution's default Ice packages. `libzeroc-ice-dev` provides the headers, libraries, CMake package, and `slice2cpp`. The official Noble repository publishes Ice 3.8.3 as `3.8.3-1`; check the available version before installing. A newer patch does not satisfy this project's exact version requirement. If APT no longer lists the pin, use an official 3.8.3 binary distribution rather than installing an unpinned version.

If the host already has Ice 3.7, inspect the APT dry run before installing: Ice 3.8 can replace the shared Python binding, compilers, and Slice packages. If other projects rely on 3.7, keep the host packages unchanged and use an isolated environment for IceFace.

```sh
sudo apt update
sudo apt install ca-certificates curl build-essential cmake libopencv-dev libjpeg-dev python3.12-venv
curl -fLO https://download.zeroc.com/ice/3.8/ubuntu24.04/ice-repo-3.8_1.0_all.deb
sudo apt install ./ice-repo-3.8_1.0_all.deb
sudo apt update
apt-cache policy libzeroc-ice-dev python3-zeroc-ice
apt-get -s install libzeroc-ice-dev=3.8.3-1 python3-zeroc-ice=3.8.3-1
sudo apt install libzeroc-ice-dev=3.8.3-1 python3-zeroc-ice=3.8.3-1

/usr/bin/python3.12 -m venv --system-site-packages .venv
.venv/bin/python -c 'import Ice; assert Ice.stringVersion() == "3.8.3"'
cmake -S server -B build -DCMAKE_BUILD_TYPE=Release
cmake --build build --parallel
```

The Ubuntu virtual environment uses the APT-provided Python binding. Install only the test tools there if needed, as described below, to avoid reinstalling Ice with pip.

### macOS (secondary)

Use the [Homebrew](https://brew.sh/) bottles for Ice, OpenCV, and `jpeg-turbo`, and Apple's command-line tools (`xcode-select --install` if needed). Check that the formula installed Ice 3.8.3; if Homebrew has moved to another patch, obtain the exact version through ZeroC rather than using a different release.

```sh
brew install --force-bottle cmake ice opencv jpeg-turbo python@3.12
test "$("$(brew --prefix ice)/bin/slice2cpp" --version 2>&1)" = 3.8.3
python3.12 -m venv .venv
.venv/bin/python -m pip install -r client/requirements.txt
.venv/bin/python -c 'import Ice; assert Ice.stringVersion() == "3.8.3"'
cmake -S server -B build -DCMAKE_BUILD_TYPE=Release \
  -DCMAKE_PREFIX_PATH="$(brew --prefix ice);$(brew --prefix opencv);$(brew --prefix jpeg-turbo)"
cmake --build build --parallel
```

### Run locally

Copy the example once:

```sh
cp .env.example .env
```

The programs use environment variables and do not read `.env` automatically. `SERVER_HOST` is a literal IP with no zone or brackets (default `127.0.0.1`). It is the C++ bind address and the bridge's Ice destination. `SERVER_PORT` defaults to `10000`, and `HTTP_PORT` defaults to `8765`. Both ports must be in `1–65535`. The HTTP bridge always binds to `127.0.0.1`.

Start the server in one terminal and the bridge in another. Load `.env` separately in **each** terminal:

```sh
# Terminal 1: server
set -a
source .env
set +a
./build/server
```

```sh
# Terminal 2: bridge
set -a
source .env
set +a
.venv/bin/python client/client.py
```

The bridge opens your browser automatically; if it cannot, open <http://127.0.0.1:8765> (or the URL printed by the bridge). Press Ctrl+C in each terminal to stop the programs.

### Run across two networks with ZeroTier

1. Install [ZeroTier](https://docs.zerotier.com/) on the desktop connected to home Internet and on the notebook connected to mobile Internet. Join both to the same **private** ZeroTier network and authorize only these devices.
2. Find the **desktop's ZeroTier-assigned IP** in the network dashboard. In `.env` on both machines, set `SERVER_HOST` to that address and use the same `SERVER_PORT`. Do not use the notebook's IP or the desktop's public address.
3. Start the C++ server on the desktop and the Python bridge on the notebook using the terminal commands above. If a firewall rule is needed, allow the chosen TCP server port only from the authorized notebook on the ZeroTier interface. Do not forward the port from the Internet.
4. On the notebook, use the local browser URL printed by the bridge and process an image. No HTTP port needs to be exposed to the network.

---

## Testing

`client/requirements.txt` lists the Python binding and both test tools. If you installed the requirements file during setup, the test tools are already available. If you installed the Ice binding through APT, add only the test tools:

```sh
.venv/bin/python -m pip install pytest Pillow
```

From the project root, run the five unit cases without starting either service:

```sh
.venv/bin/python -m pytest -q tests/test_client.py
```

For the 19 integration cases, build and start both services using the commands above. Leave them running and load the same `HTTP_PORT` in the test terminal:

```sh
set -a
source .env
set +a
.venv/bin/python -m pytest -q tests/test_integration.py
```

The 24 automated cases include invalid uploads as well as successful images with known expected counts.

Manual checks:

1. Open the Spanish UI on desktop and at a narrow viewport. Pick a JPEG or PNG with visible frontal faces and verify that the original preview appears.
2. Process a photo in all four modes. Check that detect draws rectangles, blur softens faces, pixelate shows coarse squares, and extract gives one crop per detection. Check the count, timing, and `IceFace-<mode>-<number>.jpg` downloads. Try extract on a photo without faces and verify the no-face message.
3. While leaving the bridge and browser running, stop the C++ server and submit again. Check for the Spanish connection error (HTTP 503). Restart the server and submit again without restarting the bridge.
4. Repeat a successful request and the disconnect/recovery check from the notebook over ZeroTier. Confirm both machines use the desktop's ZeroTier IP for Ice and the notebook's browser still uses loopback.

---

## Limitations

- Haar detection works best on frontal faces and can miss faces or report false positives. Inspect blurred or pixelated images before sharing them; effects do not guarantee anonymity.
- Ice calls time out after 30 seconds. Both Ice peers set `Ice.MessageSizeMax` to `32768` KiB; unusually large aggregate results can hit that limit even when the input is valid.
- The bridge sends a JSON error before closing a rejected upload. It briefly discards bytes already being sent ([RFC 9112 §9.6](https://www.rfc-editor.org/rfc/rfc9112.html#section-9.6)); clients that keep writing past the bounded cleanup may see a transport error instead.
- This prototype does not provide Ice transport encryption or authentication. Use loopback or a private, authorized network. **Do not expose it to the public Internet.**

---

## Authors

**Zihao Xiao** and **Jesús Tapia Martin**

Universidad de La Frontera · Sistemas Distribuidos · Professor Dr. Patricio Galeas

---

## Acknowledgments

IceFace uses [ZeroC Ice](https://zeroc.com/ice) and [OpenCV](https://opencv.org/). The [frontal-face Haar cascade](https://github.com/opencv/opencv/blob/4.12.0/data/haarcascades/haarcascade_frontalface_default.xml) is the unchanged OpenCV 4.12.0 asset by Rainer Lienhart and retains its embedded Intel license.

The face fixtures use NASA's public-domain portrait of Eileen Collins ([S99-00858](https://images.nasa.gov/details/S99-00858)), from the [scikit-image v0.25.2 copy](https://raw.githubusercontent.com/scikit-image/scikit-image/v0.25.2/skimage/data/astronaut.png). With Pillow 10.2.0, crop `(128, 24, 320, 216)` and resize to 224 × 224 with Lanczos for `single_face.jpg`. Paste two copies at `(16, 16)` and `(272, 16)` on a 512 × 256 solid RGB `(128, 128, 128)` canvas for `multiple_faces.jpg`; use the same solid canvas without portraits for `no_faces.jpg`. Save all three as JPEG with quality 95 and subsampling 0.
