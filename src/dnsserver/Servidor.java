package dnsserver;

import java.io.File;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketException;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class Servidor {

	// CONSTANTES

	private static final int PUERTO = 5300;
	private static final int LONG_MAX_UDP = 512; // Tamaño máximo de mensaje DNS por UDP
	public static final int NUM_HILOS = 10; // Número máximo de hilos para atendes las peticiones concurrentemente

	// FICHERO XML QUE CONTIENE LAS ZONAS QUE CONTIENE EL SERVIDOR
	private static final String FICHERO_ZONAS = "config/zonas.xml";

	private static final String FICHERO_BLOQUEO = "config/bloqueo.txt";

	// DNS EXTERNO
	private static final String DNS_EXTERNO = "8.8.8.8";
	private static final int PUERTO_DNS_EXTERNO = 53;

	public static void main(String[] args) {
		Zonas zonas;
		try {
			zonas = new Zonas(new File(FICHERO_ZONAS));

			System.out.println("Fichero XML cargado: " + FICHERO_ZONAS);
			System.out.println("Número de zonas: " + zonas.getNumZonas());
			System.out.println(zonas);
			System.out.println("Número de hosts: " + zonas.getNumHosts());
		} catch (IllegalArgumentException e) {
			System.out.println("ERROR en " + FICHERO_ZONAS + ". " + e.getMessage());
			return;
		}

		Bloqueo bloqueo = new Bloqueo(new File(FICHERO_BLOQUEO));

		Estadisticas estadisticas = new Estadisticas();
		ResolutorConsulta resolutorConsulta = new ResolutorConsulta(zonas,
				new InetSocketAddress(DNS_EXTERNO, PUERTO_DNS_EXTERNO), estadisticas, bloqueo);

		// Lanzamos el servidor de administración TCP
		ServidorAdmin servidorAdmin = new ServidorAdmin(resolutorConsulta, FICHERO_ZONAS);
		Thread hiloAdmin = new Thread(servidorAdmin, "HiloServidorAdminTcp");
		hiloAdmin.start();

		// Creamos pool de hilos para procesamiento condurrente de consultas UDP y otro
		// para TCP
		// UDP y TCP usan pools independientes para que la carga de uno no consuma los hilos destinados al otro.
		ExecutorService poolUDP = Executors.newFixedThreadPool(NUM_HILOS);

		ExecutorService poolTCP = Executors.newFixedThreadPool(NUM_HILOS);

		// Lanzamos el servidor TCP
		ServidorTcp servidorTcp = new ServidorTcp(resolutorConsulta, poolTCP);
		Thread hiloTcp = new Thread(servidorTcp, "Hilo-ServidorDnsTcp");
		hiloTcp.start();

		try (DatagramSocket datagramSocket = new DatagramSocket(PUERTO)) {
			System.out.println("Servidor DNS UDP escuchando en el puerto " + PUERTO + " (" + NUM_HILOS + " hilos)");
			atenderPeticionesConcurrentemente(datagramSocket, resolutorConsulta, poolUDP);
		} catch (SocketException e) {
			System.out.println("ERROR al abrir el puerto " + PUERTO);
			System.out.println(e.getMessage());
		} finally {
			poolUDP.shutdown();
			poolTCP.shutdown();
		}
	}

	private static void atenderPeticionesConcurrentemente(DatagramSocket socket, ResolutorConsulta resolutor,
			ExecutorService pool) {
		while (!socket.isClosed()) {
			try {
				byte[] buffer = new byte[LONG_MAX_UDP];
				DatagramPacket paqueteUDPCliente = new DatagramPacket(buffer, buffer.length);
				socket.receive(paqueteUDPCliente);

				// Copiamos los bytes recibidos para que la tarea de cada hilo tenga sus propios
				// datos (aislados)
				final byte[] datosPeticion = Arrays.copyOf(paqueteUDPCliente.getData(), paqueteUDPCliente.getLength());
				final InetAddress clienteAddress = paqueteUDPCliente.getAddress();
				final int clientePort = paqueteUDPCliente.getPort();

				pool.execute(new Runnable() {
					public void run() {
						byte[] respuesta = resolutor.resolver(datosPeticion, datosPeticion.length, false);

						if (respuesta != null) {
							try {
								DatagramPacket paqueteRespuesta = new DatagramPacket(respuesta, respuesta.length,
										clienteAddress, clientePort);
								socket.send(paqueteRespuesta);
							} catch (IOException e) {
								System.out.println("ERROR al enviar la respuesta al cliente: " + e.getMessage());
							}
						}
						System.out.println(resolutor.getEstadisticas());
					}
				});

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
