<h1 align="center">IceFace</h1>
<p align="center"><em>Detección y procesamiento distribuido de rostros en imágenes mediante ZeroC Ice.</em></p>

<p align="center">
  <a href="https://github.com/zeroc-ice/ice/releases/tag/v3.8.3"><img src="https://img.shields.io/badge/ZeroC_Ice-3.8.3-0078D4?style=for-the-badge" alt="ZeroC Ice 3.8.3"></a>
  <a href="https://www.python.org/downloads/"><img src="https://img.shields.io/badge/Python-3.12-3776AB?style=for-the-badge&amp;logo=python&amp;logoColor=white" alt="Python 3.12"></a>
  <a href="https://fastapi.tiangolo.com/"><img src="https://img.shields.io/badge/FastAPI-009688?style=for-the-badge&amp;logo=fastapi&amp;logoColor=white" alt="FastAPI"></a>
  <a href="https://openjdk.org/projects/jdk/21/"><img src="https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge" alt="Java 21"></a>
  <a href="https://docs.gradle.org/9.9.4/release-notes.html"><img src="https://img.shields.io/badge/Gradle-9.9.4-02303A?style=for-the-badge&amp;logo=gradle&amp;logoColor=white" alt="Gradle 9.9.4"></a>
  <a href="https://opencv.org/"><img src="https://img.shields.io/badge/OpenCV-4.6-5C3EE8?style=for-the-badge&amp;logo=opencv&amp;logoColor=white" alt="OpenCV 4.6"></a>
</p>

<p align="center">
  <a href="#descripción-general">Descripción general</a> ·
  <a href="#funcionalidades">Funcionalidades</a> ·
  <a href="#funcionamiento">Funcionamiento</a> ·
  <a href="#instalación">Instalación</a> ·
  <a href="#ejecución">Ejecución</a> ·
  <a href="#documentación">Documentación</a>
</p>

> **Autores:** Zihao Xiao y Jesús Tapia Martin  
> Universidad de La Frontera · Sistemas Distribuidos · Profesor Dr. Patricio Galeas

## Descripción general

IceFace es un sistema distribuido de carácter académico para la detección y el procesamiento de rostros en imágenes. El usuario puede cargar una imagen mediante una interfaz web, seleccionar un modo de procesamiento y descargar las imágenes resultantes. La interfaz también muestra la cantidad de rostros detectados y el tiempo de procesamiento del servidor.

## Funcionalidades

IceFace ofrece cuatro modos de procesamiento:

- **Detectar:** dibuja rectángulos alrededor de los rostros detectados.
- **Difuminar:** aplica desenfoque a los rostros detectados.
- **Pixelar:** aplica un efecto de pixelado a los rostros detectados.
- **Extraer:** devuelve una imagen independiente por cada rostro detectado.

> **Imágenes admitidas:** JPEG y PNG, de hasta 10 MiB y 16 megapíxeles. Todas las imágenes resultantes se devuelven en formato JPEG.

## Funcionamiento

La interfaz, el cliente y el servidor trabajan en conjunto para procesar cada imagen:

1. El usuario selecciona una imagen y un modo de procesamiento en el navegador.
2. El cliente Python recibe la solicitud mediante FastAPI y la envía al servidor Java utilizando ZeroC Ice.
3. El servidor Java utiliza OpenCV para detectar los rostros y aplicar la operación seleccionada.
4. El servidor devuelve las imágenes resultantes al cliente, que las muestra en el navegador.

Ambos programas utilizan el mismo [contrato Slice](slice/Detector.ice), que define la operación remota y los datos que intercambian.

## Instalación

Los comandos deben ejecutarse desde la raíz del proyecto, salvo que se indique lo contrario.

### Linux

#### Servidor

1. Instalar Java 21 y OpenCV.

   ```bash
   sudo apt update
   sudo apt install openjdk-21-jdk libopencv-java
   ```

#### Cliente

1. Instalar Python 3.12 y configurar el [repositorio oficial de ZeroC Ice](https://www.zeroc.com/ice/downloads/3.8/python) para Ubuntu 24.04 o distribuciones compatibles.

   ```bash
   sudo apt update
   sudo apt install python3.12-venv wget

   wget https://download.zeroc.com/ice/3.8/ubuntu24.04/ice-repo-3.8_1.0.0_all.deb -O /tmp/ice-repo.deb
   sudo dpkg -i /tmp/ice-repo.deb
   sudo apt update
   apt-cache policy python3-zeroc-ice
   apt-get -s install python3-zeroc-ice=3.8.3-1
   ```

   > Antes de instalar Ice, comprobar que la versión requerida esté disponible y que APT no reemplace paquetes necesarios para otros proyectos.

2. Instalar Ice y preparar el entorno virtual de Python.

   ```bash
   sudo apt install python3-zeroc-ice=3.8.3-1
   python3.12 -m venv --system-site-packages .venv
   source .venv/bin/activate
   python -m pip install fastapi uvicorn pytest Pillow
   ```

### macOS

> El servidor requiere Linux debido a la configuración actual de OpenCV. Solo se contempla la instalación del cliente en macOS, pendiente de verificación.

1. Instalar Python 3.12 mediante [Homebrew](https://brew.sh/) y preparar el entorno virtual con sus dependencias.

   ```bash
   brew install python@3.12
   python3.12 -m venv .venv
   source .venv/bin/activate
   python -m pip install zeroc-ice==3.8.3 fastapi uvicorn pytest Pillow
   ```

### Generación de código Slice

Después de instalar el cliente en Linux o macOS, generar y verificar el código Python.

```bash
source .venv/bin/activate
slice2py --version
slice2py --output-dir . slice/Detector.ice
python -c 'import Ice; assert Ice.stringVersion() == "3.8.3"; import IceFace'
```

## Ejecución

### Ejecución local

1. Iniciar el servidor en una terminal.

   ```bash
   cd server
   ./gradlew run
   ```

   > Gradle Wrapper descarga las dependencias, genera el código Java a partir de Slice y compila el servidor automáticamente. No requiere instalar Gradle. Si faltan permisos de ejecución, se puede ejecutar `chmod +x server/gradlew` desde la raíz del proyecto.

2. Iniciar el cliente en otra terminal, desde la raíz del proyecto.

   ```bash
   source .venv/bin/activate
   python -m client.client
   ```

3. Abrir [http://127.0.0.1:8765](http://127.0.0.1:8765) en el navegador.

> Por defecto, Ice utiliza `127.0.0.1:10000` y la interfaz web utiliza el puerto `8765`. No se necesita configurar un archivo `.env` para la ejecución local con estos valores. Para detener los programas, se debe presionar Ctrl+C.

### Ejecución distribuida

1. Instalar [ZeroTier](https://docs.zerotier.com/) en ambos equipos y autorizarlos en una misma red privada.
2. Copiar la configuración de ejemplo en ambos equipos.

   ```bash
   cp .env.example .env
   ```

3. Configurar `SERVER_HOST` en ambos archivos `.env` con la dirección IP de ZeroTier del equipo servidor. Mantener el mismo `SERVER_PORT`.

4. Cargar la configuración en cada terminal antes de ejecutar los programas siguiendo los pasos de ejecución local.

   ```bash
   set -a
   source .env
   set +a
   ```

5. Abrir la interfaz web en el equipo cliente, utilizando el puerto HTTP configurado.

> **Nota:** el archivo `.env` no se carga automáticamente. Si se necesita una regla de firewall, se debe permitir únicamente el acceso del cliente autorizado al puerto TCP de Ice mediante ZeroTier. No se deben exponer los puertos de Ice ni HTTP a Internet.

## Documentación

Para obtener más información sobre la implementación y la verificación del sistema:

- [Arquitectura e implementación](docs/architecture.md).
- [Pruebas y verificación](docs/testing.md).
