package dnsserver;

public class MensajeDns {

	private static final int LONG_CABECERA = 12; // La cabecera DNS son 6 campos de 2 bytes
	private int id, flags, numPreguntas, numRespuestas, numAutoridad, numExtra;
	public MensajeDns(byte[] datos, int longitud) {
		if(longitud < LONG_CABECERA) {
			throw new IllegalArgumentException("Datagrama demasiado corto (" + longitud + " bytes)");
		}
		
		id = leerDosBytes(datos, 0);
		flags = leerDosBytes(datos, 2);
		numPreguntas = leerDosBytes(datos, 4);
		numRespuestas = leerDosBytes(datos, 6);
		numAutoridad = leerDosBytes(datos, 8);
		numExtra = leerDosBytes(datos, 10);
	}
	
	private static int leerDosBytes(byte[] datos, int posicion) {
		int primero = datos[posicion] & 0xFF; // Convierto el byte con signo a byte sin signo
		int segundo = datos[posicion + 1] & 0xFF;
		
		return primero * 256 + segundo;
	}
	
	public String toString() {
		return("ID = " + id +
				"| flags = 0x" + String.format("%04x", flags) +
				"| preguntas = " + numPreguntas +
				"| respuestas = " + numRespuestas +
				"| autoridad = " + numAutoridad +
				"| extra = " + numExtra);
	}
}
