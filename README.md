# MiniServidor DNS 

Servidor DNS completo, concurrente y autónomo desarrollado en Java desde cero, sin frameworks ni librerías externas. La aplicación implementa la especificación del protocolo DNS descrita en la norma RFC 1035, soportando comunicación tanto sobre UDP como sobre TCP, truncado de datagramas mediante el flag TC, resolución autoritativa mediante archivos XML de zonas, almacenamiento en caché local con control de tiempo de vida (TTL), reenvío recursivo a servidores raíz/externos, filtrado dinámico de dominios prohibidos y una consola de administración remota basada en TCP.

---

## 1. Estructura del Proyecto

El código fuente se organiza dentro del paquete `dnsserver`, respetando la separación entre la lógica central del servidor, los componentes de administración y las herramientas de pruebas de rendimiento.

```text
.
├── config/
│   ├── zonas.xml        # Definición de zonas locales autoritativas y registros A
│   ├── zonas.dtd        # Document Type Definition para la validación del esquema XML
│   └── bloqueo.txt      # Archivo plano con la lista inicial de dominios bloqueados
├── src/
│   └── dnsserver/
│       ├── Servidor.java          # Clase principal: arranque de servicios UDP y TCP
│       ├── MensajeDns.java        # Parser y constructor binario del protocolo DNS (RFC 1035)
│       ├── Host.java              # Modelo de datos para hosts, direcciones IP y TTL
│       ├── Zonas.java             # Carga y gestión en memoria de zonas XML mediante DOM
│       ├── ResolutorConsulta.java # Motor central de decisión y flujo de resolución
│       ├── Cache.java             # Caché en memoria con control de TTL y purga periódica
│       ├── Estadisticas.java      # Contadores de métricas de servicio con exclusión mutua
│       ├── Bloqueo.java           # Gestor de lista negra de dominios para filtrado
│       ├── ServidorAdmin.java     # Servicio TCP multihilo para la consola de administración
│       ├── ClienteAdmin.java      # Cliente de línea de comandos (CLI) para administración
│       ├── ServidorTcp.java       # Servicio DNS sobre TCP con encuadre de 2 bytes
│       └── tools/
│           └── CargaCliente.java  # Cliente de pruebas de carga concurrente y estrés
├── out/                 # Directorio de salida para la compilación (.class)
└── README.md            # Documentación técnica y memoria del proyecto
```

---

## 2. Arquitectura y Decisiones de Diseño

### 2.1 Ausencia de Librerías Externas
El servidor ha sido diseñado utilizando exclusivamente las APIs nativas de Java (`java.net`, `java.io`, `java.util`, `javax.xml.parsers`). La decodificación y ensamblado de paquetes binarios DNS se realiza directamente sobre arrays de bytes (`byte[]`), aplicando operaciones a nivel de bit (máscaras y desplazamientos) para manipular la cabecera y las secciones de pregunta y respuesta.

### 2.2 Concurrencia y Sincronización
- **Pool de Hilos Reutilizables:** Las consultas UDP y TCP entrantes son procesadas de forma asíncrona mediante pools de hilos de tamaño fijo (`ExecutorService` con `Executors.newFixedThreadPool(10)`). Esto evita la sobrecarga por creación continua de hilos y protege al servidor frente a ataques de denegación de servicio (DoS).
- **Exclusión Mutua (`synchronized`):** El acceso a los recursos compartidos (`Estadisticas`, `Bloqueo`, `Cache`, `Zonas`) se protege mediante bloques y métodos estáticos sincronizados (`synchronized`). Esto garantiza la coherencia de datos ante accesos concurrentes de múltiples hilos.
- **Aislamiento de Datagramas UDP:** Para evitar la corrupción de memoria por condiciones de carrera entre hilos que atienden peticiones simultáneas, el paquete recibido por la toma UDP se clona en un array independiente (`Arrays.copyOf`) antes de ser entregado al hilo ejecutor.

### 2.3 Procesamiento XML y DOM
La carga del archivo `config/zonas.xml` se realiza mediante el analizador sintáctico DOM (`DocumentBuilderFactory`). Se valida la gramática contra la DTD `config/zonas.dtd` antes de volcar las zonas y los registros de tipo A en mapas en memoria (`Map<String, Host>`).

---

## 3. Protocolo DNS y Formato Binario (RFC 1035)

### 3.1 Estructura de la Cabecera (12 Bytes)
Cada mensaje DNS transmitido o recibido consta de una cabecera fija de 12 bytes organizada en 6 campos de 16 bits (2 bytes) expresados en orden de red (*Big-Endian*):

| Bytes | Campo | Descripción |
| :--- | :--- | :--- |
| **0–1** | **ID** | Identificador de 16 bits asignado por el cliente para asociar peticiones y respuestas. |
| **2–3** | **Flags** | Campo de control de 16 bits con los modificadores de la consulta/respuesta. |
| **4–5** | **QDCOUNT** | Número de preguntas en la sección Question (habitualmente 1). |
| **6–7** | **ANCOUNT** | Número de registros de respuesta en la sección Answer. |
| **8–9** | **NSCOUNT** | Número de registros de autoridad en la sección Authority. |
| **10–11** | **ARCOUNT** | Número de registros adicionales en la sección Additional. |

### 3.2 Desglose de los Flags

El campo de flags (bytes 2 y 3) condensa el estado del protocolo según la siguiente disposición de bits:

- **Bit 15 - QR (Query/Response):** `0` para consultas, `1` para respuestas (`0x8000`).
- **Bits 14–11 - CODOP:** Código de operación. `0` indica consulta estándar (QUERY).
- **Bit 10 - AA (Authoritative Answer):** Establecido a `1` (`0x0400`) cuando la respuesta proviene de una zona autoritativa local cargada desde la configuración XML.
- **Bit 9 - TC (Truncated):** Establecido a `1` (`0x0200`) cuando la respuesta en UDP supera el límite de 512 bytes, notificando al cliente que debe reintentar la consulta por TCP.
- **Bit 8 - RD (Recursion Desired):** Indica si el cliente solicita que el servidor resuelva recursivamente el dominio si no lo posee en sus zonas localmente (`0x0100`).
- **Bit 7 - RA (Recursion Available):** El servidor lo establece a `1` (`0x0080`) para indicar que la resolución recursiva está disponible.
- **Bits 6–4 - Z:** Reservados (valor `0`).
- **Bits 3–0 - RCODE (Response Code):** Código del resultado de la operación:
  - `0 (NOERROR)`: Consulta resuelta con éxito.
  - `1 (FORMERR)`: Error de formato en la consulta recibida.
  - `2 (SERVFAIL)`: Fallo del servidor o imposibilidad de contactar con el DNS externo.
  - `3 (NXDOMAIN)`: El dominio no existe en la zona autoritativa local.

### 3.3 Codificación de Nombres y Compresión
- **Etiquetas (Labels):** Los nombres de dominio no utilizan puntos ASCII como separadores en el cable binario. Se transmiten como una serie de etiquetas compuestas por un byte de longitud seguido de los bytes de texto ASCII, finalizando con un byte nulo (`0x00`).
- **Punteros de Compresión:** Para reducir el tamaño de las respuestas, se utilizan punteros de 2 bytes cuyo primer par de bits es `11` (`0xC000`), apuntando a la posición offset de la cabecera donde el nombre ya fue escrito previamente.

### 3.4 Truncado en UDP y Encuadre en TCP
- **Truncado UDP (512 Bytes):** Si una respuesta contiene múltiples registros A que sobrepasan los 512 bytes del límite estándar de UDP, la clase `MensajeDns` trunca la lista de respuestas a las IPs que caben exactamente en el espacio permitido, activa la bandera `TC = 1` y ajusta el contador `ANCOUNT`.
- **Encuadre TCP (Framing):** En el protocolo TCP, al tratarse de un flujo continuo de bytes, la especificación RFC 1035 exige anteponer a cada paquete un entero de 2 bytes (`readUnsignedShort()` / `writeShort()`) que indica la longitud exacta en bytes de la consulta o respuesta que le precede.

---

## 4. Flujo de Resolución de Consultas

Cuando una consulta entra al servidor, la clase `ResolutorConsulta` ejecuta la siguiente jerarquía de decisión:

1. **Filtro de Bloqueo:** Se comprueba si el dominio está en la lista de bloqueo (`Bloqueo`). Si coincide, se devuelve inmediatamente la dirección nula `0.0.0.0`.
2. **Zona Autoritativa Local:** Se busca si el dominio pertenece a alguna zona cargada desde `config/zonas.xml`. Si existe, se devuelve la respuesta con el flag `AA = 1`.
3. **Caché Local:** Se consulta el mapa en memoria de la clase `Cache`. Si existe una entrada no expirada según su TTL, se devuelve directamente la respuesta guardada.
4. **Reenvío Externo:** Si no está en local ni en caché, se reenvía el datagrama al servidor DNS público (Google DNS `8.8.8.8:53`). Al recibir la respuesta externa, se almacena en la caché local respetando el TTL devuelto y se entrega al cliente original.

---

## 5. Consola TCP de Administración Remote (Puerto 5335)

El servicio `ServidorAdmin` abre un puerto TCP en `127.0.0.1:5335` que permite gestionar el comportamiento del servidor en caliente mediante un protocolo basado en líneas de texto.

| Comando | Descripción |
| :--- | :--- |
| `HELP` | Muestra el listado de comandos y sintaxis disponibles. |
| `STATS` | Muestra los contadores globales de rendimiento y métricas acumuladas. |
| `BLOCK <dominio>` | Añade en caliente un dominio a la lista de bloqueo sin reiniciar el servidor. |
| `UNBLOCK <dominio>` | Elimina un dominio de la lista de bloqueo en caliente. |
| `FLUSH` | Vacía inmediatamente todas las entradas almacenadas en la caché. |
| `RELOAD` | Recarga dinámicamente el archivo de zonas XML desde el disco. |
| `QUIT` | Cierra la sesión de administración TCP. |

---

## 6. Instrucciones de Compilación y Ejecución

### Prerrequisitos
- Java Development Kit (JDK) 11 o posterior.
- Herramientas de pruebas de red (`dig`, `nc` / `netcat`).

### Compilación
Desde la raíz del directorio del proyecto, compilar todas las fuentes Java hacia el directorio de salida `out/`:
```bash
javac -d out $(find src -name "*.java")
```

### Ejecución del Servidor DNS
```bash
java -cp out dnsserver.Servidor
```
Al arrancar, la consola mostrará los tres servicios en escucha:
- Consola de Administración TCP en `127.0.0.1:5335`.
- Servicio DNS sobre TCP en `0.0.0.0:5300`.
- Servicio DNS sobre UDP en `0.0.0.0:5300` (Pool de 10 hilos).

### Ejecución del Cliente de Administración TCP
En una ventana de terminal secundaria:
```bash
java -cp out dnsserver.ClienteAdmin
```

---

## 7. Guía de Pruebas

Esta sección detalla la secuencia exacta de ejecución de las clases de Java y las herramientas de red necesarias para verificar todas las funcionalidades del proyecto en una presentación o evaluación.

### Orden de Ejecución de Clases

Para realizar la batería completa de pruebas se requiere abrir **tres terminales independientes**:

#### Paso 1: Arranque del Servidor DNS Principal
- **Clase a ejecutar:** `dnsserver.Servidor` (`src/dnsserver/Servidor.java`)
- **Comando:**
  ```bash
  java -cp out dnsserver.Servidor
  ```
- Al iniciarse, realiza el parseo DOM del fichero `config/zonas.xml`, carga la lista `config/bloqueo.txt`, crea el pool multihilo (`ExecutorService` con 10 hilos), y levanta los servicios de red:
  - Servidor DNS UDP en el puerto `5300`.
  - Servidor DNS TCP en el puerto `5300`.
  - Consola de Administración TCP (`ServidorAdmin`) en el puerto `5335`.
  Debe estar corriendo antes de ejecutar cualquier cliente o consulta.

#### Paso 2: Conexión del Cliente de Administración TCP
- **Clase a ejecutar:** `dnsserver.ClienteAdmin` (`src/dnsserver/ClienteAdmin.java`)
- **Comando:**
  ```bash
  java -cp out dnsserver.ClienteAdmin
  ```
- `ClienteAdmin.java` es el cliente CLI interactivo que abre un socket TCP hacia `127.0.0.1:5335`. Nos permite inspeccionar y modificar el comportamiento del servidor en tiempo real (bloquear/desbloquear dominios, vaciar caché, recargar zonas) sin detener el servicio DNS.

#### Paso 3: Ejecución de Consultas de Red y Pruebas Funcionales
- **Herramienta a ejecutar:** `dig` (o `nslookup` / `nc`)

**Prueba 3.1: Consulta Autoritativa a Zona Local**
```bash
dig @127.0.0.1 -p 5300 unirioja.es
```
- Demuestra que el servidor identifica correctamente una zona local autoritativa definida en `config/zonas.xml`, devolviendo la IP configurada (`139.47.67.129`) y activando la bandera `aa` (*Authoritative Answer*).

**Prueba 3.2: Reenvío Externo y Almacenamiento en Caché**
```bash
# Primera consulta (Reenvío externo)
dig @127.0.0.1 -p 5300 marca.com

# Segunda consulta (Respuesta desde caché)
dig @127.0.0.1 -p 5300 marca.com
```
- Demuestra la resolución recursiva por reenvío hacia `8.8.8.8` cuando el dominio no es local. La segunda consulta inmediata se resuelve desde la caché en memoria (`Cache.java`) en un tiempo inferior a 1 ms.

**Prueba 3.3: Truncado en UDP y Conmutación a TCP**
```bash
# Consulta UDP sin reintento automático (+ignore)
dig @127.0.0.1 -p 5300 cluster.local +ignore

# Consulta directa por TCP
dig @127.0.0.1 -p 5300 cluster.local +tcp
```
- Al consultar `cluster.local` (host con más de 30 IPs en la zona local), la respuesta supera los 512 bytes. La primera consulta verifica que el servidor activa la bandera de truncado `TC = 1` (`0x0200`) y acota el paquete UDP. La segunda consulta ejecuta `ServidorTcp.java` verificando el encuadre de 2 bytes y la transferencia completa de todos los registros sobre TCP.

**Prueba 3.4: Modificación Dinámica en Caliente (Consola TCP)**
En la Terminal 2 (`ClienteAdmin`):
```text
admin> BLOCK marca.com
200 OK: Dominio 'marca.com' añadido a la lista de bloqueo
```
En la Terminal 3 (`dig`):
```bash
dig @127.0.0.1 -p 5300 marca.com
```
- Demuestra la interacción entre la consola TCP y el resolutor. Al aplicar `BLOCK`, las consultas posteriores a `marca.com` son interceptadas por `Bloqueo.java` respondiendo inmediatamente con la IP `0.0.0.0`. En la Terminal 2 se puede ejecutar `UNBLOCK marca.com` para restaurar la resolución habitual.

#### Paso 4: Prueba de Estrés y Concurrencia Multihilo
- **Clase a ejecutar:** `dnsserver.tools.CargaCliente` (`src/dnsserver/tools/CargaCliente.java`)
- **Comando:**
  ```bash
  java -cp out dnsserver.tools.CargaCliente
  ```
- `CargaCliente.java` es la clase de pruebas de rendimiento desarrollada en el paquete `tools`. Lanza 20 hilos concurrentes que envían simultáneamente 200 consultas UDP coordinadas mediante un cerrojo de sincronización `CountDownLatch`. Permite evaluar el comportamiento del pool de hilos del servidor (`ExecutorService`) y comprobar que la exclusión mutua mediante `synchronized` mantiene la consistencia de los contadores en `Estadisticas.java`, verificándose el invariante:
  `Total Peticiones = Zonas + Caché + Reenviadas + Bloqueadas + Errores`

---