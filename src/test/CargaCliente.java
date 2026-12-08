package test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;

public class CargaCliente {

	private static final String IP_SERVIDOR = "127.0.0.1";
	private static final int PUERTO = 5300;
	private static final int LONG_MAX_UDP = 512; // Tamaño máximo de mensaje DNS por UDP

	private static final String[] DOMINIOS_PRUEBA = { "CeroDiez.testCero", "badexample", "example.com",
			"badexample.com", "CeroDiez.testCero" };

	private static int respuestasCorrectas = 0; // Coincicencia de id
	private static int respuestasFallidas = 0; // o timeout

	public static void main(String[] args) throws InterruptedException {
		int numHilos = 20;
		int consultasPorHilo = 10;
		int totalPeticionesEsperadas = numHilos * consultasPorHilo;

		System.out.println("--- PRUABE DE CARGA CONCURRENTE ---");
		System.out.println("- Hilos: " + numHilos);
		System.out.println("- Consultas por hilo: " + consultasPorHilo);
		System.out.println("- Total de consultas a enviar" + totalPeticionesEsperadas);

		CountDownLatch inicioSincronizado = new CountDownLatch(1);
		CountDownLatch finHilos = new CountDownLatch(numHilos);

		long tiempoInicio = System.currentTimeMillis();

		for (int i = 0; i < numHilos; i++) {
			int idHilo = i;
			new Thread(new Runnable() {
				public void run() {
					try {
						inicioSincronizado.await();

						try (DatagramSocket socket = new DatagramSocket()) {
							socket.setSoTimeout(3000);
							InetAddress address = InetAddress.getByName(IP_SERVIDOR);

							for (int j = 0; j < consultasPorHilo; j++) {
								int idConsulta = (idHilo * 1000) + j + 1;
								String dominio = DOMINIOS_PRUEBA[j % DOMINIOS_PRUEBA.length];

								byte[] paqueteConsulta = construirConsultaDns(idConsulta, dominio);
								DatagramPacket paqueteEnvio = new DatagramPacket(paqueteConsulta,
										paqueteConsulta.length, address, PUERTO);
								socket.send(paqueteEnvio);

								byte[] bufferRespuesta = new byte[LONG_MAX_UDP];
								DatagramPacket paqueteRecibido = new DatagramPacket(bufferRespuesta,
										bufferRespuesta.length);
								socket.receive(paqueteRecibido);

								int idRecibido = ((bufferRespuesta[0] & 0xFF) * 256) + (bufferRespuesta[1] & 0xFF);

								// Esta prueba considera correcta una respuesta si coincide el ID. No valida el
								// contenido ni la resolución DNS.
								if (idRecibido == idConsulta) {
									incrementarCorrectas();
								} else
									incrementarFallidas();

							}
						}
					} catch (Exception e) {
						incrementarFallidas();
					} finally {
						finHilos.countDown();
					}
				}
			}).start();
		}

		inicioSincronizado.countDown();
		finHilos.await();

		long tiempoTranscurrido = System.currentTimeMillis() - tiempoInicio;

		System.out.println("--- RESULTADOS DE LA PRUEBA --");
		System.out.println("- Tiempo transcurrido: " + tiempoTranscurrido + " ms");
		mostarResultados();

	}

	protected static byte[] construirConsultaDns(int idConsulta, String dominio) throws IOException {
		ByteArrayOutputStream baos = new ByteArrayOutputStream();
		DataOutputStream dos = new DataOutputStream(baos);

		// CABECERA DNS (12 bytes)
		dos.writeShort(idConsulta); // ID de la consulta (2 bytes)
		dos.writeShort(0x0100); // Flags: Recursión deseada RD=1 (2 bytes)
		dos.writeShort(1); // Número de preguntas = 1 (2 bytes)
		dos.writeShort(0); // Número de respuestas = 0 (2 bytes)
		dos.writeShort(0); // Registros de autoridad = 0 (2 bytes)
		dos.writeShort(0); // Registros adicionales = 0 (2 bytes)

		// NOMBRE DEL DOMINIO (Etiquetas / Labels)
		String[] partes = dominio.split("\\.");
		for (String parte : partes) {
			byte[] bytesParte = parte.getBytes(StandardCharsets.US_ASCII);
			dos.writeByte(bytesParte.length); // Longitud de la etiqueta
			dos.write(bytesParte); // Caracteres de la etiqueta
		}
		dos.writeByte(0); // Byte 0 de fin de nombre

		// TIPO Y CLASE
		dos.writeShort(1); // Tipo A (IPv4) (2 bytes)
		dos.writeShort(1); // Clase IN (Internet) (2 bytes)
		dos.flush();
		return baos.toByteArray();
	}

	private static synchronized void incrementarCorrectas() {
		respuestasCorrectas++;
	}

	private static synchronized void incrementarFallidas() {
		respuestasFallidas++;
	}

	private static synchronized void mostarResultados() {
		System.out.println("Respuestas correctas: " + respuestasCorrectas);
		System.out.println("Respuestas fallidas: " + respuestasFallidas);
	}
}
