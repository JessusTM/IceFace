<h1 align="center"><em>Pruebas y verificación</em></h1>

## Objetivo

Verificar que IceFace procese correctamente las imágenes, devuelva los resultados esperados y gestione las entradas incorrectas y los fallos de conexión.

El sistema recibe las imágenes desde el navegador, las envía al servidor Java mediante ZeroC Ice y devuelve los resultados al usuario:

```text
Navegador ── HTTP ── Cliente Python ── ZeroC Ice ── Servidor Java
```

Las pruebas se presentan como **casos de prueba (CP)**. Cada caso indica qué se prueba, qué resultado se espera y, cuando es automatizado, qué test lo verifica.

## Tipos de pruebas

| Tipo | Qué se verifica | Casos | Ejecuciones |
| --- | --- | ---: | ---: |
| Unitaria (CP-U) | Una función de forma aislada. | 1 | 5 |
| Integración (CP-I) | El funcionamiento del sistema mediante solicitudes HTTP reales. | 9 | 19 |
| **Total automatizado** | | **10** | **24** |

Un caso puede ejecutarse varias veces con diferentes entradas. También se incluyen tres casos manuales (CP-M) para comprobar aspectos que las pruebas automatizadas no cubren.

## Pruebas unitarias

Se encuentran en [`test_client.py`](../tests/test_client.py) y no requieren que el sistema esté en ejecución.

### CP-U-01 — Validación del tamaño de una imagen

Comprueba que se acepten únicamente tamaños mayores que cero y de hasta 10 MiB (10.485.760 bytes).

| Tamaño de entrada | Resultado esperado |
| --- | --- |
| −1 y 0 bytes | Rechazado |
| 1 byte y 10.485.760 bytes | Aceptado |
| 10.485.761 bytes | Rechazado |

**Test:** `test_validate_image_size` (5 ejecuciones).

## Pruebas de integración

Se encuentran en [`test_integration.py`](../tests/test_integration.py). Envían solicitudes al cliente Python sin utilizar el navegador, para comprobar tanto el procesamiento de las imágenes como el rechazo de solicitudes incorrectas.

### Procesamiento de imágenes válidas

Se utilizan tres imágenes con cantidades conocidas de rostros, disponibles en [`tests/images/`](../tests/images/). Cada una se procesa con los cuatro modos de IceFace.

| Imagen | Rostros esperados | Detectar, difuminar y pixelar | Extraer |
| --- | ---: | --- | --- |
| [single_face.jpg](../tests/images/single_face.jpg) | 1 | 1 imagen completa por modo | 1 recorte |
| [multiple_faces.jpg](../tests/images/multiple_faces.jpg) | 2 | 1 imagen completa por modo | 2 recortes |
| [no_faces.jpg](../tests/images/no_faces.jpg) | 0 | 1 imagen completa por modo | Ningún recorte |

Cuando la solicitud es exitosa (HTTP 200), se comprueba que:

- La cantidad de rostros sea la esperada y el tiempo de procesamiento sea un número entero no negativo, expresado en milisegundos.
- Los resultados sean imágenes JPEG válidas. Las imágenes completas conservan sus dimensiones y los recortes son menores que la original, con un mínimo de 30 × 30 píxeles.
- La respuesta JSON contenga exactamente `images`, `faceCount` y `timeMs`. Las imágenes resultantes se devuelven como texto mediante Base64.

| Caso de prueba | Qué se prueba y resultado esperado | Test (ejecuciones) |
| --- | --- | --- |
| **CP-I-01:** Imágenes con rostros | Los cuatro modos devuelven la cantidad de rostros y las imágenes esperadas para uno y dos rostros. | `test_process_valid_image` (8) |
| **CP-I-02:** Imagen sin rostros | No detectar rostros no es un error. Se devuelve una imagen completa o una lista vacía al extraer. | `test_process_valid_image` (4) |
| **CP-I-03:** Imagen PNG | Se procesa un PNG con un rostro en el modo detectar. Se devuelve un JPEG completo y se detecta un rostro. | `test_accept_png_image` (1) |
| **CP-I-04:** Diferencias entre modos | Al procesar la misma imagen con los cuatro modos, los resultados son distintos según sus píxeles y dimensiones. | `test_modes_produce_different_images` (1) |

### Validación de entradas y operaciones

El sistema debe rechazar las solicitudes incorrectas e informar por qué. En estos casos se espera un error HTTP 400 y una respuesta JSON que contenga únicamente el campo `error` con el mensaje correspondiente.

| Caso de prueba | Entrada y resultado esperado | Test (ejecuciones) |
| --- | --- | --- |
| **CP-I-05:** Imagen dañada | JPEG incompleto: se rechaza aunque conserve su cabecera. | `test_reject_invalid_image` (1, `damaged`) |
| **CP-I-06:** Imagen vacía | Solicitud de 0 bytes: se rechaza por su tamaño. | `test_reject_invalid_image` (1, `empty`) |
| **CP-I-07:** Archivo demasiado pesado | PNG de 2000 × 2000 píxeles y más de 10 MiB: se rechaza antes de enviar la imagen, al recibir las cabeceras HTTP (sin respuesta HTTP 100). | `test_reject_oversized_file` (1) |
| **CP-I-08:** Imagen demasiado grande | PNG de 4000 × 4001 píxeles y menos de 10 MiB: se rechaza por superar los 16 megapíxeles. | `test_reject_excessive_dimensions` (1) |
| **CP-I-09:** Operación desconocida | Imagen válida enviada a `/unknown`: se rechaza porque la operación no existe. | `test_reject_unknown_mode` (1) |

> **¿Por qué hay dos límites de tamaño?** Una imagen puede ocupar poco espacio en disco, pero tener demasiados píxeles. Por eso se comprueban ambos límites por separado.

Las entradas dañadas, vacías y los PNG adicionales se generan durante las pruebas.

## Ejecución de las pruebas

Primero, completar la instalación y la generación del código Slice descritas en el [README](../README.md). Se requiere `pytest` y `Pillow` en el entorno virtual.

### Unitarias

Desde la raíz del proyecto, con el entorno virtual activado:

```bash
python -m pytest -v tests/test_client.py
```

### Integración

Iniciar ambos programas en terminales separadas:

**Terminal 1 — Servidor Java**

```bash
cd server
./gradlew run
```

**Terminal 2 — Cliente Python (desde la raíz)**

```bash
source .venv/bin/activate
python -m client.client
```

**Terminal 3 — Pruebas (desde la raíz, con el entorno virtual activado)**

```bash
python -m pytest -v tests/test_integration.py
```

Con el cliente y el servidor activos, también se pueden ejecutar todas las pruebas:

```bash
python -m pytest -v tests/
```

## Pruebas manuales

Complementan las pruebas automatizadas mediante el uso de la interfaz web y la comunicación entre equipos.

| Caso de prueba | Procedimiento | Resultado esperado |
| --- | --- | --- |
| **CP-M-01:** Interfaz web | Cargar una imagen, probar los cuatro modos y descargar los resultados. Repetir con una imagen sin rostros y un archivo de formato no admitido. | Se muestran los efectos, recortes, cantidad de rostros y tiempo. Las imágenes pueden descargarse y se informa si no hay recortes o el formato es incorrecto. |
| **CP-M-02:** Comunicación distribuida | Ejecutar el cliente y el servidor en dos equipos de una red privada y procesar una imagen. | El servidor recibe la solicitud remota y el resultado se muestra en el navegador del cliente. |
| **CP-M-03:** Recuperación de conexión | Procesar una imagen, detener el servidor, repetir la solicitud y reiniciar el servidor sin cerrar el cliente. | Se informa el problema de conexión (HTTP 503 en los fallos contemplados). Al recuperar la conexión, una nueva solicitud funciona. |

