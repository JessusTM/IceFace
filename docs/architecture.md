<h1 align="center"><em>Arquitectura</em></h1>

> [!NOTE]
> Este documento explica cómo funciona IceFace y por qué se tomaron sus principales decisiones de diseño. Para la instalación y el uso, véase el [README](../README.md).

## Contenidos

- [Descripción general](#descripción-general)
- [Comunicación y Slice](#comunicación-y-slice)
- [Implementación del cliente](#implementación-del-cliente)
- [Implementación del servidor](#implementación-del-servidor)
- [Consideraciones operativas](#consideraciones-operativas)

---

## Descripción general

IceFace demuestra la comunicación orientada a objetos entre procesos distribuidos mediante ZeroC Ice. Un cliente puede invocar métodos de un objeto ubicado en otro proceso, incluso en un equipo distinto. En IceFace, ese objeto remoto se encarga de detectar y procesar rostros.

El sistema separa tres responsabilidades:

- **Interfaz web:** gestiona la interacción con el usuario.
- **Cliente Python:** recibe las solicitudes HTTP y se comunica con el servicio remoto.
- **Servidor Java:** realiza la detección de rostros y el procesamiento de imágenes.

Esta separación permite que el cliente y el servidor utilicen distintos lenguajes de programación y compartan un mismo contrato de comunicación.

---

## Comunicación y Slice

### Canales de comunicación

Los componentes se conectan mediante dos mecanismos de comunicación:

- **HTTP:** conecta el navegador con el cliente Python y permite que JavaScript envíe solicitudes.
- **ZeroC Ice:** conecta el cliente Python con el servidor Java y permite invocar métodos de un objeto remoto sin implementar un protocolo de comunicación propio.

### Contrato compartido

Dado que Python y Java utilizan distintas representaciones de datos, ambos necesitan una interfaz común. Esta se define en [`Detector.ice`](../slice/Detector.ice):

- `Image` e `Images`: los bytes de una imagen y una colección de imágenes.
- `Mode`: las operaciones de procesamiento disponibles.
- `Result`: las imágenes JPEG resultantes, la cantidad de rostros y el tiempo de procesamiento.
- `InvalidImage`: una excepción para las imágenes rechazadas.
- `Detector.process`: la operación remota que recibe una imagen y su modo de procesamiento.

> **Slice** es el lenguaje de definición de interfaces (IDL) de ZeroC Ice. Define las operaciones de los objetos remotos y sus compiladores generan el código correspondiente para Python y Java.

### Invocación remota

El servidor crea un objeto de la clase Java `DetectorI`, que implementa la interfaz `Detector` definida en Slice. Tres conceptos de Ice permiten que el cliente acceda a este objeto:

1. **Identidad (identity):** el nombre `detector` identifica al objeto remoto.
2. **Adaptador de objetos (object adapter):** recibe las solicitudes del cliente y las dirige al objeto correspondiente.
3. **Proxy:** el cliente lo utiliza para invocar la operación `process` del objeto.

> **¿Qué es un proxy?** Es un representante local de un objeto remoto. En IceFace, permite que Python invoque `process` en el servidor Java como si se tratara de un método local, mientras Ice gestiona la comunicación por red.

Esto permite que ambas aplicaciones se centren en sus propias responsabilidades mientras Ice gestiona la comunicación.

---

## Implementación del cliente

Se eligió Python por la facilidad con que se integra con Ice y las tecnologías web. FastAPI gestiona las rutas y solicitudes HTTP, mientras que Uvicorn ejecuta el servidor HTTP. De esta manera, se evita implementar un servidor web propio.

### Responsabilidades

- [`client.py`](../client/client.py): sirve la interfaz web, valida las solicitudes y prepara las respuestas.
- [`ice_client.py`](../client/ice_client.py): inicializa Ice, crea el proxy e invoca la operación remota.
- [`error_handlers.py`](../client/error_handlers.py): convierte las excepciones en respuestas de error JSON con un formato uniforme.
- [`web/`](../client/web/): contiene el HTML, CSS y JavaScript utilizados por el navegador.

### Gestión de solicitudes

Antes de leer una imagen enviada por el usuario, el cliente comprueba su tamaño declarado para rechazar anticipadamente los archivos que superan el límite permitido. Luego, envía la imagen al servidor remoto mediante un proxy compartido.

El proxy se crea una sola vez y se reutiliza.

> [!NOTE]
> Como las llamadas a Ice son síncronas, se ejecutan en un hilo de trabajo (worker thread), es decir, un hilo de ejecución separado. Así, la espera de la respuesta del servidor no impide que FastAPI atienda otras solicitudes.

Cuando finaliza el procesamiento, el cliente convierte los bytes de las imágenes JPEG resultantes a Base64 y los devuelve junto con la cantidad de rostros y el tiempo de procesamiento.

> **¿Por qué Base64?** JSON no puede representar directamente los datos binarios de una imagen. Base64 convierte esos bytes en texto para que puedan incluirse en una respuesta JSON.

Si una solicitud falla, los manejadores de errores convierten la excepción en un mensaje de error JSON con el código de estado HTTP correspondiente:

- `400` — solicitud inválida o imagen rechazada.
- `404` — recurso web desconocido.
- `503` — fallo de conexión con Ice o tiempo de espera agotado.
- `500` — error interno inesperado.

De esta forma, el cliente gestiona la comunicación y las respuestas, mientras que el procesamiento de imágenes queda a cargo del servidor.

---

## Implementación del servidor

### Decisiones tecnológicas

Se eligió Java porque es un lenguaje conocido por el equipo y cuenta con soporte oficial de ZeroC Ice. El plugin oficial de Ice para Gradle genera el código Java a partir del contrato Slice durante la compilación, y Gradle Wrapper garantiza el uso de una misma versión de la herramienta de construcción.

OpenCV proporciona los algoritmos necesarios para procesar imágenes. Su paquete oficial para Ubuntu, `libopencv-java`, incluye las vinculaciones para Java y la biblioteca nativa, lo que evita compilar OpenCV desde su código fuente. Se utiliza Java 21 por compatibilidad con la biblioteca de OpenCV instalada.

### Responsabilidades

El servidor contiene tres clases, ubicadas en [`server/src/main/java/iceface/server/`](../server/src/main/java/iceface/server/):

- `Server.java`: inicia Ice, registra el detector y gestiona el cierre del servidor.
- `DetectorI.java`: implementa la operación remota y procesa las imágenes.
- `ImageValidator.java`: valida las imágenes antes de que OpenCV las procese.

El servidor valida las imágenes de forma independiente del cliente Python, ya que otros clientes de Ice podrían acceder directamente a él. ImageIO de Java identifica el formato real de la imagen y sus dimensiones antes de decodificarla. También comprueba las advertencias generadas durante la decodificación de archivos JPEG para detectar daños que un decodificador podría tolerar.

### Detección y procesamiento de rostros

Después de la validación, la imagen se convierte a escala de grises y se mejora su contraste mediante la ecualización del histograma.

> **¿Por qué?** La escala de grises elimina el color, que no es necesario para este detector, y la ecualización del histograma facilita la distinción entre las regiones claras y oscuras.

A continuación, OpenCV localiza los rostros mediante la [cascada de Haar para rostros frontales](https://github.com/opencv/opencv/blob/4.12.0/data/haarcascades/haarcascade_frontalface_default.xml) y sus parámetros de detección predeterminados.

> **Cascada de Haar:** es un modelo entrenado que busca patrones visuales asociados con rostros frontales en una imagen. Permite evitar el entrenamiento de un nuevo modelo de detección.

Las regiones en las que se detectan rostros se utilizan para aplicar la operación seleccionada:

- **Detección:** dibuja rectángulos verdes. El grosor corresponde al mayor valor entre dos píxeles y el ancho de la imagen dividido por 400, de modo que los rectángulos sean visibles en imágenes de mayor tamaño.
- **Difuminado:** suaviza los detalles del rostro al combinar los colores de píxeles cercanos (desenfoque gaussiano). La intensidad del desenfoque (sigma) corresponde a una décima parte del ancho del rostro, por lo que los rostros más grandes reciben un mayor desenfoque. OpenCV determina automáticamente el tamaño del filtro.
- **Pixelado:** reduce cada rostro a una cuadrícula de 10 × 10 píxeles y lo amplía nuevamente para crear bloques visibles. El tamaño de la cuadrícula se definió para IceFace.
- **Extracción:** devuelve cada rostro detectado como una imagen JPEG independiente.

La detección, el difuminado y el pixelado devuelven una imagen JPEG de las dimensiones originales, incluso cuando no se detectan rostros. En ese caso, la extracción devuelve una lista vacía.

---

## Consideraciones operativas

Para mantener una comunicación y un uso de recursos predecibles, el sistema utiliza las siguientes configuraciones:

- **Red:** `SERVER_HOST` y `SERVER_PORT` identifican el servicio Ice. `HTTP_PORT` configura la interfaz web local, que solo escucha conexiones de loopback.
- **Límites de las imágenes:** archivos JPEG y PNG de hasta 10 MiB y 16.000.000 de píxeles. Estos límites reducen el consumo excesivo de memoria durante la carga y la decodificación.
- **Llamadas remotas:** un tiempo máximo de espera de 30 segundos evita que el cliente espere indefinidamente. Tanto el cliente como el servidor Ice tienen un límite de 32 MiB por mensaje.
- **Tiempo de procesamiento:** incluye la validación, el procesamiento y la codificación JPEG en el servidor, pero excluye la comunicación por red y la espera para acceder al clasificador.

> [!IMPORTANT]
> IceFace debe utilizarse en una red privada de confianza o mediante loopback. Su conexión Ice no cuenta con autenticación a nivel de aplicación ni cifrado de transporte. La detección puede pasar por alto algunos rostros, y el difuminado y el pixelado no garantizan el anonimato.

El documento de [pruebas](testing.md) describe los procedimientos de verificación y sus resultados.
