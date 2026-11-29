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
	private static final int TIPO_AAAA = 28; //IPv6
	
	private int tipo, clase, finPregunta; // finPregunta -> posición del byte que va después de la pregunta
	
	private static final int TTL = 60; // Segundos que dejamos al cliente recordar la respuesta
	private static final int LONG_REGISTRO_A = 16; // Tamaño del registro la respuesta (tipo A)
	
	// CONSTRUCTOR Y MÉTODOS
	
	public MensajeDns(byte[] datos, int longitud) {
		if(longitud < LONG_CABECERA) {
			throw new IllegalArgumentException("Datagrama demasiado corto (" + longitud + " bytes)");
		}
		
		id = leerDosBytes(datos, 0);
		flags = leerDosBytes(datos, 2);
		numPreguntas = leerDosBytes(datos, 4);
		
		if(numPreguntas != 1) {
			throw new IllegalArgumentException("Se esperaba una pregunta (hay " + numPreguntas + ")");
		}
		leerNombre(datos, longitud);
		
		if(finNombre + 4 > longitud) {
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
		return("ID = " + id +
				" | flags = 0x" + String.format("%04x", flags) +
				" | es_consulta = " + esConsulta() +
				" | CODOP = " + getCodop() +
				" |resolucion_deseada = " + resolicionDeseada() +
				" | preguntas = " + numPreguntas +
				" | respuestas = " + numRespuestas +
				" | autoridad = " + numAutoridad +
				" | adicional = " + numAdicional) +
				" | nombre = " + nombre +
				" | tipo = " + getNombreTipo() +
				" | clase = " + clase;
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
		
		while(!finEtiqueta) {
			if(posicion >= longitud) {
				throw new IllegalArgumentException("El nombre termina sin el byte 00");
			}
			
			// Obtenemos el valor que representa la longitud de la etiqueta. Con ello, Añadimos al resultado el contenido de esa etiqueta.
			// El siguiente byte representará la longitud de la siguiente etiqueta.
			// Continuamos concatenando las etiquietas hasta llegar al 00, que representa el final del nombre.
			int longEtiqueta = datos[posicion] & 0xFF;
			posicion++;
			
			if(longEtiqueta == 0) {
				finEtiqueta = true;
			}
			else {
				if(longEtiqueta > LONG_MAX_ETIQUETA) {
					throw new IllegalArgumentException("Etiqueta no válida (longitud " + longEtiqueta + " > 63)");
				}
				if(posicion + longEtiqueta > longitud) {
					throw new IllegalArgumentException("La etiqueta se sale del datagrama");
				}
				
				// Si la variable resultado ya contiene parte del nombre, debemos concatenar con un "."
				// Es el caracter de separación. Ejemplo: unirioja.es, con "unirioja" y "es" siendo nuestras etiquetas
				if(resultado.length() > 0) {
					resultado += ".";
				}
				// Después de poner el "." (si procede), continuamos con la etiqueta
				resultado += new String(datos, posicion, longEtiqueta, StandardCharsets.US_ASCII);
				// Avanzamos a la siguiente etiqueta
				posicion += longEtiqueta;
			}
		}
		
		if(resultado.length() == 0) {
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
	
	public String getNombreTipo() {
		switch (tipo) {
		case TIPO_A: return "A";
		case 2: return "NS";
		case 5: return "CNAME";
		case 15: return "MX";
		case 16: return "TXT";
		case TIPO_AAAA: return "AAAA";			
		default: return "TIPO(" + tipo + ")";
		}
	}
	
	private byte[] construirBaseRespuesta(byte[] datosConsulta, int bytesExtra) {
		// Copiamos los bytes solo hasta el final de la pregunta
		// Si la consulta tae un registro EDNS, so lo copiamos -> Tenemos que poner el num de registros adicionales a cero
		byte[] respuesta = Arrays.copyOf(datosConsulta, finPregunta + bytesExtra);
		
		int flagRespuesta = 0x8000 | 0x0080; // OR bit a bit -> Activamos el bit 15 (es una respuesta) y el 7 (resolución disponible)
		if(resolicionDeseada()) {
			flagRespuesta = flagRespuesta | 0x0100; // Activamos también el bit 8 (resolución deseada)
		}
		
		// Añadimos los flags a la respuesta, y el resto lo dejamos vacío (en 0)
		escribirDosBytes(respuesta, 2, flagRespuesta);
		// Los bytes 4 y 5 nos los hemos saltado porque ya los hemos copiado en la inicialización de la respuesta
		escribirDosBytes(respuesta, 6, 0); // Num de respuestas
		escribirDosBytes(respuesta, 8, 0); // Num de registros de autoridad
		escribirDosBytes(respuesta, 10, 0); // Num de registros adicionales
		
		return respuesta;
	}
	
	// Para construir una respuesta vacía, sin registros
	public byte[] construirRespuestaVacia(byte[] datosConsulta) {
		return construirBaseRespuesta(datosConsulta, 0);
	}
	
	// Para construir una respuesta con un registro de tipo A. Apunta a la IP indicada
	public byte[] construirRespuestaA(byte[] datosConsulta, byte[] ip) {
		if(ip.length != 4) {
			throw new IllegalArgumentException("Es IPv4, debe tener 4 bytes (tiene " + ip.length + ")");
		}
		
		byte[] respuesta = construirBaseRespuesta(datosConsulta, LONG_REGISTRO_A);
		escribirDosBytes(respuesta, 6, 1); // Num de respuestas -> 1
		escribirDosBytes(respuesta, finPregunta, LONG_CABECERA | 0xC000); // Nombre -> puntero al byte 12 (donde ya tenemos el nombre)
		escribirDosBytes(respuesta, finPregunta + 2, TIPO_A); // Tipo -> A
		escribirDosBytes(respuesta, finPregunta + 4, 1); // Clase -> IN
		escribirDosBytes(respuesta, finPregunta + 6, 0); // TTL (2 bytes más altos)
		escribirDosBytes(respuesta, finPregunta + 8, TTL); // TTL (2 bytes más bajos)
		escribirDosBytes(respuesta, finPregunta + 10, 4); // Longitud de los datos -> 4
		
		for (int i = 0; i < 4; i++) {
			respuesta[finPregunta + 12 + i] = ip[i];
		}
		
		return respuesta;
	}
}
