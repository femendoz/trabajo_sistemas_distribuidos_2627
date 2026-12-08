package dnsserver;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public class MensajeDns {

	// VARIABLES

	private static final int LONG_CABECERA = 12; // La cabecera DNS son 6 campos de 2 bytes

	private int id, flags, numPreguntas, numRespuestas, numAutoridad, numAdicional;

	private static final int LONG_MAX_ETIQUETA = 63; // Longitud máxima que puede ocupar la etiqueta

	private String nombre;
	private int finNombre; // Posición del byte que va después del nombre

	// Tipo de la pregunta
	public static final int TIPO_A = 1; // IPv4
	private static final int TIPO_AAAA = 28; // IPv6

	private int tipo, clase, finPregunta; // finPregunta -> posición del byte que va después de la pregunta

	private static final int LONG_REGISTRO_A = 16; // Tamaño del registro la respuesta (tipo A)

	// CÓDIGOS DE RERSULTADO
	public static final int RCOD_NOERROR = 0; // Sin error
	public static final int RCOD_NXDOMAIN = 3; // El nombre no existe
	public static final int RCOD_SERVFAIL = 2; // El servidor no ha podido resolver la consulta

	// CONSTRUCTOR Y MÉTODOS

	public MensajeDns(byte[] datos, int longitud) {
		if (longitud < LONG_CABECERA) {
			throw new IllegalArgumentException("Datagrama demasiado corto (" + longitud + " bytes)");
		}

		id = leerDosBytes(datos, 0);
		flags = leerDosBytes(datos, 2);
		numPreguntas = leerDosBytes(datos, 4);

		if (numPreguntas != 1) {
			throw new IllegalArgumentException("Se esperaba una pregunta (hay " + numPreguntas + ")");
		}
		leerNombre(datos, longitud);

		if (finNombre + 4 > longitud) {
			throw new IllegalArgumentException("Faltan tipo y clase de la pregunta");
		}

		tipo = leerDosBytes(datos, finNombre);
		clase = leerDosBytes(datos, finNombre + 2);
		finPregunta = finNombre + 4; // El tipo y la clase comienzan después del nombre y tiene tamaño 4 bytes

		numRespuestas = leerDosBytes(datos, 6);
		numAutoridad = leerDosBytes(datos, 8);
		numAdicional = leerDosBytes(datos, 10);
	}

	private static int leerDosBytes(byte[] datos, int posicion) {
		int primero = datos[posicion] & 0xFF; // Convierto el byte con signo a byte sin signo
		int segundo = datos[posicion + 1] & 0xFF;

		return primero * 256 + segundo;
	}

	private static void escribirDosBytes(byte datos[], int posicion, int valor) {
		// Escribimos el valor (tamaño 2 bytes), en la posición indicada por parámetros
		datos[posicion] = (byte) (valor / 256);
		datos[posicion + 1] = (byte) (valor % 256);
	}

	public String toString() {
		return ("ID = " + id + " | flags = 0x" + String.format("%04x", flags) + " | es_consulta = " + esConsulta()
				+ " | CODOP = " + getCodop() + " |resolucion_deseada = " + resolicionDeseada() + " | preguntas = "
				+ numPreguntas + " | respuestas = " + numRespuestas + " | autoridad = " + numAutoridad
				+ " | adicional = " + numAdicional) + " | nombre = " + nombre + " | tipo = " + getNombreTipo()
				+ " | clase = " + clase;
	}

	// Bit 15 de los flags
	// 0 -> consulta
	// 1 -> respuesta
	public boolean esConsulta() {
		return flags < 32768; // 2^15 = 32768
	}

	// Bits del 14 al 11 -> CODOP
	public int getCodop() {
		return (flags / 2048) % 16; // Para obtener el codop (contenido entre los bits 14 y 11 -> 4 bits)
		// 2^11 = 2048 y 2^4 = 16
	}

	// Bit 8 -> indica si el cliente quiere que el servidor resuelva la consulta
	public boolean resolicionDeseada() {
		return ((flags / 256) % 2) == 1;
	}

	// Lee el nombre de la pregunta (comienza a partir del byte 12) y lo guarda
	private void leerNombre(byte[] datos, int longitud) {
		String resultado = "";
		int posicion = LONG_CABECERA;
		boolean finEtiqueta = false;

		while (!finEtiqueta) {
			if (posicion >= longitud) {
				throw new IllegalArgumentException("El nombre termina sin el byte 00");
			}

			// Obtenemos el valor que representa la longitud de la etiqueta. Con ello,
			// Añadimos al resultado el contenido de esa etiqueta.
			// El siguiente byte representará la longitud de la siguiente etiqueta.
			// Continuamos concatenando las etiquietas hasta llegar al 00, que representa el
			// final del nombre.
			int longEtiqueta = datos[posicion] & 0xFF;
			posicion++;

			if (longEtiqueta == 0) {
				finEtiqueta = true;
			} else {
				if (longEtiqueta > LONG_MAX_ETIQUETA) {
					throw new IllegalArgumentException("Etiqueta no válida (longitud " + longEtiqueta + " > 63)");
				}
				if (posicion + longEtiqueta > longitud) {
					throw new IllegalArgumentException("La etiqueta se sale del datagrama");
				}

				// Si la variable resultado ya contiene parte del nombre, debemos concatenar con
				// un "."
				// Es el caracter de separación. Ejemplo: unirioja.es, con "unirioja" y "es"
				// siendo nuestras etiquetas
				if (resultado.length() > 0) {
					resultado += ".";
				}
				// Después de poner el "." (si procede), continuamos con la etiqueta
				resultado += new String(datos, posicion, longEtiqueta, StandardCharsets.US_ASCII).toLowerCase();
				// Avanzamos a la siguiente etiqueta
				posicion += longEtiqueta;
			}
		}

		if (resultado.length() == 0) {
			// Si el nombre es vacío
			resultado = ".";
		}

		nombre = resultado;
		finNombre = posicion;
	}

	public String getNombre() {
		return nombre;
	}

	public int getTipo() {
		return tipo;
	}

	public int getClase() {
		return clase;
	}

	public String getNombreTipo() {
		switch (tipo) {
		case TIPO_A:
			return "A";
		case 2:
			return "NS";
		case 5:
			return "CNAME";
		case 15:
			return "MX";
		case 16:
			return "TXT";
		case TIPO_AAAA:
			return "AAAA";
		default:
			return "TIPO(" + tipo + ")";
		}
	}

	// Se reconstruyen los flags de respuesta: QR y RA, RD si lo pidió el cliente,
	// AA cuando la respuesta es "nuestra" y el código de resultado indicado.
	private byte[] construirBaseRespuesta(byte[] datosConsulta, int bytesExtra, boolean autoridad, int codigo) {
		// Copiamos los bytes solo hasta el final de la pregunta
		// Si la consulta tae un registro EDNS, so lo copiamos -> Tenemos que poner el
		// num de registros adicionales a cero
		byte[] respuesta = Arrays.copyOf(datosConsulta, finPregunta + bytesExtra);

		int flagRespuesta = 0x8000 | 0x0080; // OR bit a bit -> Activamos el bit 15 (es una respuesta) y el 7
												// (resolución disponible)
		if (resolicionDeseada()) {
			flagRespuesta = flagRespuesta | 0x0100; // Activamos también el bit 8 (resolución deseada)
		}

		if (autoridad) {
			flagRespuesta = flagRespuesta | 0x0400; // Activmos en bit 10 (AA) -> Somos la autoridad del nombre;
		}

		flagRespuesta = flagRespuesta | codigo; // El código de resultado ocupa los 4 últimos bits

		// Añadimos los flags a la respuesta, y el resto lo dejamos vacío (en 0)
		escribirDosBytes(respuesta, 2, flagRespuesta);
		// Los bytes 4 y 5 nos los hemos saltado porque ya los hemos copiado en la
		// inicialización de la respuesta
		escribirDosBytes(respuesta, 6, 0); // Num de respuestas
		escribirDosBytes(respuesta, 8, 0); // Num de registros de autoridad
		escribirDosBytes(respuesta, 10, 0); // Num de registros adicionales

		return respuesta;
	}

	// Para construir una respuesta vacía, sin registros
	public byte[] construirRespuestaVacia(byte[] datosConsulta, int codigo, boolean autoridad) {
		return construirBaseRespuesta(datosConsulta, 0, autoridad, codigo);
	}

	// Para construir una respuesta con un registro de tipo A. Apunta a la IP
	// indicada
	// En UDP se limita el paquete a 512 bytes -> solo se incluyen registros A
	// completos y se activa TC si no caben todos.
	public byte[] construirRespuestaA(byte[] datosConsulta, byte[][] ips, int ttl, boolean autoridad, boolean esTcp) {

		int ipsAIncluir = ips.length;
		boolean truncado = false;

		// Si el tamaño es suprerior a 512 bytes -> activamos bit truncado (TC)
		if (!esTcp && finPregunta + ips.length * LONG_REGISTRO_A > 512) {
			truncado = true;
			// Veamos cuantas Ips completas caben en los 512 bytes
			ipsAIncluir = (512 - finPregunta) / LONG_REGISTRO_A;
		}

		byte[] respuesta = construirBaseRespuesta(datosConsulta, ipsAIncluir * LONG_REGISTRO_A, autoridad,
				RCOD_NOERROR);

		if (truncado) {
			// Activamos el bit 9 -> TC
			int flags = leerDosBytes(respuesta, 2);
			escribirDosBytes(respuesta, 2, flags | 0x0200);
		}

		escribirDosBytes(respuesta, 6, ipsAIncluir); // Escribimos el número de respuestas -> una por cada ip
		for (int i = 0; i < ipsAIncluir; i++) {
			if (ips[i].length != 4) {
				throw new IllegalArgumentException("Es IPv4, debe tener 4 bytes (tiene " + ips[i].length + ")");
			}

			int pos = finPregunta + i * LONG_REGISTRO_A; // Posición deonde comienza el registro i (cada uno de ellos
															// ocupa 16 bytes)
			escribirDosBytes(respuesta, pos, LONG_CABECERA | 0xC000); // Nombre -> puntero al byte 12 (donde tenemos el
																		// nombre)
			escribirDosBytes(respuesta, pos + 2, TIPO_A); // Tipo -> A
			escribirDosBytes(respuesta, pos + 4, 1); // Clase -> IN
			escribirDosBytes(respuesta, pos + 6, ttl / 65536); // TTL (2 bytes más altos)
			escribirDosBytes(respuesta, pos + 8, ttl % 65536); // TTL (2 bytes más bajos)
			escribirDosBytes(respuesta, pos + 10, 4); // Longitud de los datos -> 4

			for (int j = 0; j < 4; j++) {
				respuesta[pos + 12 + j] = ips[i][j];
			}
		}

		return respuesta;
	}

	public byte[] construirConsultaParaReenvio(byte[] datosConsulta) {
		// Copiamos la pregunta hasta el final de la consulta
		byte[] consulta = Arrays.copyOf(datosConsulta, finPregunta);

		escribirDosBytes(consulta, 2, 0x0100); // Bit 8 -> pedimos que nos resuelva la consulta
		escribirDosBytes(consulta, 6, 0); // Num respuestas
		escribirDosBytes(consulta, 8, 0); // Num de registros de autoridad
		escribirDosBytes(consulta, 10, 0); // Num de registros adicionales

		return consulta;
	}

	public boolean mismoId(byte[] respuestaExterna) {
		return leerDosBytes(respuestaExterna, 0) == id;
	}

	public byte[] adaptarRespuesta(byte[] respuestaExterna) {
		byte[] respuesta = Arrays.copyOf(respuestaExterna, respuestaExterna.length);
		escribirDosBytes(respuesta, 0, id);

		int flagsExterna = leerDosBytes(respuestaExterna, 2);
		int codigo = flagsExterna % 16; // Código de resultado del DNS externo -> loos 4 últimos bits
		int flagsRespuesta = 0x8000 | 0x0080 | codigo; // Respuesta con resolición disponiblo y el mismo código

		if (resolicionDeseada()) {
			flagsRespuesta = flagsRespuesta | 0x0100;
		}
		if ((flagsExterna / 512) % 2 == 1) {
			flagsRespuesta = flagsRespuesta | 0x0200; // Bit 9 (TC) -> lo dejamos como en la respuesta externa
		}

		escribirDosBytes(respuesta, 2, flagsRespuesta);
		return respuesta;
	}
}
