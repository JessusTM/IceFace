<h1 align="center">IceFace</h1>
<p align="center"><em>Distributed face detection and image processing with ZeroC Ice.</em></p>
<p align="center">
  <a href="https://github.com/zeroc-ice/ice/releases/tag/v3.8.3"><img src="https://img.shields.io/badge/ZeroC_Ice-3.8.3-0078D4?style=for-the-badge" alt="ZeroC Ice 3.8.3"></a>
  <a href="https://www.python.org/downloads/"><img src="https://img.shields.io/badge/Python-3.12-3776AB?style=for-the-badge&amp;logo=python&amp;logoColor=white" alt="Python 3.12"></a>
  <a href="https://openjdk.org/projects/jdk/21/"><img src="https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge" alt="Java 21"></a>
  <a href="https://opencv.org/"><img src="https://img.shields.io/badge/OpenCV-4.6-5C3EE8?style=for-the-badge&amp;logo=opencv&amp;logoColor=white" alt="OpenCV 4.6"></a>
  <a href="https://fastapi.tiangolo.com/"><img src="https://img.shields.io/badge/FastAPI-009688?style=for-the-badge&amp;logo=fastapi&amp;logoColor=white" alt="FastAPI"></a>
  <a href="https://docs.gradle.org/9.9.4/release-notes.html"><img src="https://img.shields.io/badge/Gradle-9.9.4-02303A?style=for-the-badge&amp;logo=gradle&amp;logoColor=white" alt="Gradle 9.9.4"></a>
</p>

<p align="center">
  <a href="#overview">Overview</a> ·
  <a href="#capabilities">Capabilities</a> ·
  <a href="#how-it-works">How It Works</a> ·
  <a href="#getting-started">Getting Started</a> ·
  <a href="#documentation">Documentation</a>
</p>

> **Authors:** Zihao Xiao and Jesús Tapia Martin  
> Universidad de La Frontera · Distributed Systems · Professor Dr. Patricio Galeas

## Overview

IceFace is an academic distributed system for detecting and processing faces in images. Users upload an image through a web interface, choose a processing mode, and download the resulting images. The interface also displays the number of detected faces and the server's processing time.

## Capabilities

IceFace provides four processing modes:

- **Detect:** Draw rectangles around detected faces.
- **Blur:** Blur detected faces.
- **Pixelate:** Pixelate detected faces.
- **Extract:** Return a separate image for each detected face.

> **Supported images:** JPEG and PNG, up to 10 MiB and 16 megapixels. All output images are returned in JPEG format.

## How It Works

The interface, client, and server work together to process each image:

1. The user selects an image and a processing mode in the browser.
2. The Python client receives the request through FastAPI and sends it to the Java server using ZeroC Ice.
3. The Java server uses OpenCV to detect faces and apply the selected operation.
4. The server returns the resulting images to the client, which displays them in the browser.

Both programs use the same [Slice contract](slice/Detector.ice), which defines the remote operation and the data exchanged between them.

## Getting Started

Follow the setup instructions for the operating system of each component. The server and client can run on the same computer or on separate computers.

Run the following commands from the project root unless otherwise indicated.

### Linux

#### Server setup

1. Install Java 21 and OpenCV using APT.

   ```bash
   sudo apt update
   sudo apt install openjdk-21-jdk libopencv-java
   ```

2. Compile the server using the Gradle Wrapper included in the project.

   ```bash
   cd server
   ./gradlew compileJava
   cd ..
   ```

   > Gradle downloads the required Java dependencies and generates the Java code from Slice automatically. No global Gradle installation is required. If necessary, make the wrapper executable with `chmod +x server/gradlew` from the project root.

#### Client setup

1. Install Python 3.12 and configure the [official ZeroC Ice repository](https://www.zeroc.com/ice/downloads/3.8/python) for Ubuntu 24.04 or compatible distributions.

   ```bash
   sudo apt update
   sudo apt install python3.12-venv wget

   wget https://download.zeroc.com/ice/3.8/ubuntu24.04/ice-repo-3.8_1.0.0_all.deb -O /tmp/ice-repo.deb
   sudo dpkg -i /tmp/ice-repo.deb
   sudo apt update
   ```

2. Check the available Ice version and review the proposed installation.

   ```bash
   apt-cache policy python3-zeroc-ice
   apt-get -s install python3-zeroc-ice=3.8.3-1
   ```

   > If Ice 3.7 is already installed, check whether APT would replace packages required by other projects before continuing.

3. Install ZeroC Ice 3.8.3.

   ```bash
   sudo apt install python3-zeroc-ice=3.8.3-1
   ```

4. Create a Python virtual environment and install the remaining dependencies.

   ```bash
   python3.12 -m venv --system-site-packages .venv
   source .venv/bin/activate
   python -m pip install fastapi uvicorn pytest Pillow
   ```

   > Ice is already installed through APT, so it does not need to be installed again with pip.

### macOS

#### Server setup

The current server uses the OpenCV Java library at `/usr/share/java/opencv.jar`, which is specific to the Linux installation. Until the server build is adapted and tested on macOS, run the Java server on a Linux computer.

#### Client setup

1. Install Python 3.12 using [Homebrew](https://brew.sh/).

   ```bash
   brew install python@3.12
   ```

2. Create and activate a virtual environment.

   ```bash
   python3.12 -m venv .venv
   source .venv/bin/activate
   ```

3. Install ZeroC Ice and the remaining Python dependencies.

   ```bash
   python -m pip install zeroc-ice==3.8.3 fastapi uvicorn pytest Pillow
   ```

### Generate the Python Slice code

After installing the client dependencies on Linux or macOS:

1. Activate the virtual environment.

   ```bash
   source .venv/bin/activate
   ```

2. Generate the Python code from the shared Slice contract.

   ```bash
   slice2py --output-dir . slice/Detector.ice
   ```

3. Verify that Ice and the generated Python package are available.

   ```bash
   slice2py --version
   python -c 'import Ice; assert Ice.stringVersion() == "3.8.3"; import IceFace'
   ```

### Configuration

Before starting either program:

1. Copy the example configuration.

   ```bash
   cp .env.example .env
   ```

2. Review the default connection settings.

   ```dotenv
   SERVER_HOST=127.0.0.1
   SERVER_PORT=10000
   HTTP_PORT=8765
   ```

   > Both programs read environment variables. The `.env` file must be loaded in each terminal before starting the corresponding program.

### Run locally

Once the server and client are ready:

1. Start the server in one terminal.

   ```bash
   set -a
   source .env
   set +a
   cd server
   ./gradlew run
   ```

2. Open another terminal at the project root and start the client.

   ```bash
   set -a
   source .env
   set +a
   source .venv/bin/activate
   python -m client.client
   ```

3. Open [http://127.0.0.1:8765](http://127.0.0.1:8765) in the browser and select an image to process.

> Press Ctrl+C in each terminal to stop the programs. If you change `HTTP_PORT`, use the configured port in the browser.

### Run across two networks

To run the server and client on separate computers:

1. Install [ZeroTier](https://docs.zerotier.com/) on both computers and authorize them in the same private network.
2. Obtain the server computer's ZeroTier IP address.
3. Set `SERVER_HOST` in both `.env` files to that IP address and use the same `SERVER_PORT`.
4. Start the server on the Linux computer and the client on the other computer using the commands above.
5. Open the web interface on the client computer.

> **Note:** If a firewall rule is necessary, allow the Ice TCP port only from the authorized client on ZeroTier. Do not expose the Ice or HTTP ports to the public Internet.

## Documentation

For more information about the implementation and how to verify the system:

- [Architecture and implementation](docs/architecture.md).
- [Testing and verification](docs/testing.md).
