package dnsserver;

import java.io.File;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.SocketException;

public class Servidor {

	// CONSTANTES

	private static final int PUERTO = 5300;
	private static final int LONG_MAX_UDP = 512; // Tamaño máximo de mensaje DNS por UDP

	// FICHERO XML QUE CONTIENE LAS ZONAS QUE CONTIENE EL SERVIDOR
	private static final String FICHERO_ZONAS = "config/zonas.xml";

	public static void main(String[] args) {
		try {
			Zonas zonas = new Zonas(new File(FICHERO_ZONAS));
			System.out.println("Fichero XML cargado: " + FICHERO_ZONAS);
			System.out.println("Número de zonas: " + zonas.getNumZonas());
			System.out.println(zonas);
			System.out.println("Número de hosts: " + zonas.getNumHosts());

			try (DatagramSocket datagramSocket = new DatagramSocket(PUERTO)) {
				System.out.println("Esuchando UDP en el puerto: " + PUERTO);
				atenderPeticion(datagramSocket, zonas);
			} catch (SocketException e) {
				System.out.println("ERROR al abrir el puerto " + PUERTO);
				System.out.println(e.getMessage());
				e.printStackTrace();
			}
		} catch (IllegalArgumentException e) {
			System.out.println("ERROR en " + FICHERO_ZONAS + ". " + e.getMessage());
			return;
		}
	}

	private static void atenderPeticion(DatagramSocket socket, Zonas zonas) {
		while (!socket.isClosed()) {
			try {
				byte[] buffer = new byte[LONG_MAX_UDP];
				DatagramPacket paqueteUDPCliente = new DatagramPacket(buffer, buffer.length);
				socket.receive(paqueteUDPCliente);

				System.out.println(
						"========================\n" + "Recibidos " + paqueteUDPCliente.getLength() + " bytes desde "
								+ paqueteUDPCliente.getAddress().getHostAddress() + ":" + paqueteUDPCliente.getPort());
				System.out.print(traduccionHex(paqueteUDPCliente.getData(), paqueteUDPCliente.getLength()));

				MensajeDns mensajeDns = new MensajeDns(paqueteUDPCliente.getData(), paqueteUDPCliente.getLength());

				// Mostramos la petición
				System.out.println(mensajeDns);

				// Mostramos respuesta (vacía)
				if (mensajeDns.esConsulta()) {
					Host host = zonas.buscar(mensajeDns.getNombre());
					byte[] respuesta;

					if (host != null) {
						if (mensajeDns.getTipo() == MensajeDns.TIPO_A) {
							respuesta = mensajeDns.construirRespuestaA(paqueteUDPCliente.getData(), host.getIps(),
									host.getTtl(), true);
						} else
							respuesta = mensajeDns.construirRespuestaVacia(paqueteUDPCliente.getData(),
									MensajeDns.RCOD_NOERROR, true); // El nombre existe, pero no tiene registros de ese
																	// tipo
					} else if (zonas.perteneceAZona(mensajeDns.getNombre())) {
						respuesta = mensajeDns.construirRespuestaVacia(paqueteUDPCliente.getData(),
								MensajeDns.RCOD_NXDOMAIN, true); // Es de una de nuestras zonas, pero ese nombre no
																	// existe
					} else
						respuesta = mensajeDns.construirRespuestaVacia(paqueteUDPCliente.getData(),
								MensajeDns.RCOD_NOERROR, false); // No es de ninguna de nuestras zonas: de momento,
																	// respuesta vacía

					DatagramPacket paqueteUDPRespuesta = new DatagramPacket(respuesta, respuesta.length,
							paqueteUDPCliente.getAddress(), paqueteUDPCliente.getPort());
					socket.send(paqueteUDPRespuesta);

					System.out.println("Respuesta del servidor enviada (" + respuesta.length + " bytes)");
					System.out.println(traduccionHex(respuesta, respuesta.length));
				} else
					System.out.println("AVISO no es una consulta");

			} catch (IllegalArgumentException e) {
				System.out.println("Datagrama descartado: " + e.getMessage());
			} catch (RuntimeException e) {
				System.out.println("ERROR al procesar un datagrama");
				e.printStackTrace();
			} catch (IOException e) {
				if (!socket.isClosed()) {
					System.out.println("ERROR de estrada/salida de un datagrama");
					System.out.println(e.getMessage());
					e.printStackTrace();
				}
			}
		}
	}

	private static String traduccionHex(byte[] datos, int longitud) {
		String resultado = "";

		for (int contLinea = 0; contLinea < longitud; contLinea += 16) {
			String hex = "";
			String ascii = "";

			for (int contByte = contLinea; contByte < contLinea + 16; contByte++) {
				if (contByte < longitud) {
					int sinSigno = datos[contByte] & 0xFF; // Convierto el byte con signo a byte sin signo
					hex += String.format("%02x ", sinSigno); // Escribo el byte en hex, con un espacio al final (para
																// separar los caracteres)
					// Si el caracter es imprimible lo muestro, y si no, escribo "."
					if (sinSigno >= 32 && sinSigno < 127) {
						ascii += (char) sinSigno;
					} else
						ascii += ".";
				} else
					hex += "   ";
			}

			resultado += String.format("%04x ", contLinea) + hex + " " + ascii + "\n";
		}

		return resultado;
	}
}
