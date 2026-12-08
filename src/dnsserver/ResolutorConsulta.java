package dnsserver;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketException;
import java.util.Arrays;

public class ResolutorConsulta {

	private static final int LONG_MAX_UDP = 512; // Tamaño máximo de mensaje DNS por UDP
	private static final int TIEMPO_MAX_EXTERNO_MS = 3000; // Tiempo máximo que esperamos a la respuesta del DNS externo
															// -> 3s
	private static final int TTL_CACHE_SEGUNDOS = 60; // TTL de las entradas en caché
	private static final int INTERVALO_PURGA_SEGUNDOS = 30; // Frecuencia del timer de purga de las entradas caché

	// Ip que devolvemos cuando un dominio está en la lista de bloqueo -> 0.0.0.0
	private static final byte[][] IP_BLOQUEADA = new byte[][] { { 0, 0, 0, 0 } };

	private final Zonas zonas;
	private final InetSocketAddress dnsExterno; // Incluye la dirección y puerto del dns externo
	private final Cache cache;
	private final Estadisticas estadisticas;
	private final Bloqueo bloqueo;

	public ResolutorConsulta(Zonas zonas, InetSocketAddress dnsExterno, Estadisticas estadisticas, Bloqueo bloqueo) {
		this.zonas = zonas;
		this.dnsExterno = dnsExterno;
		this.cache = new Cache(TTL_CACHE_SEGUNDOS, INTERVALO_PURGA_SEGUNDOS);
		this.estadisticas = estadisticas;
		this.bloqueo = bloqueo;
	}

	// Orden de resolución: bloqueo, zonas locales, caché y, por último, reenvío al
	// DNS externo.
	public byte[] resolver(byte[] datos, int longitud, boolean esTcp) {
		MensajeDns mensaje;
		estadisticas.incrementarTotal();
		try {
			mensaje = new MensajeDns(datos, longitud);
		} catch (IllegalArgumentException e) {
			System.out.println("Datagrama descartado");
			System.out.println(e.getMessage());
			estadisticas.incrementarError();
			return null;
		}

		System.out.println(mensaje);

		if (!mensaje.esConsulta()) {
			System.out.println("Mensaje ignorado (no es una consulta)");
			estadisticas.incrementarError();
			return null;
		}

		// Consultamos la lista de bloqueo
		if (bloqueo.estaBloqueado(mensaje.getNombre())) {
			System.out.println("[ORIGEN: BLOQUEO] Dominio bloqueado: " + mensaje.getNombre());
			estadisticas.incrementarBloqueadas();

			if (mensaje.getTipo() == MensajeDns.TIPO_A) {
				return mensaje.construirRespuestaA(datos, IP_BLOQUEADA, 60, false, esTcp);
			} else
				return mensaje.construirRespuestaVacia(datos, MensajeDns.RCOD_NOERROR, false);
		}

		// Buscamos en las zonas propias
		// Se comparte este bloqueo con la recarga para que la consulta no pueva obtener
		// las zonas mientras se están sustituyendo.
		synchronized (zonas) {
			Host host = zonas.buscar(mensaje.getNombre());
			if (host != null) {
				System.out.println("[ORIGEN: ZONA] Respuesta local para: " + mensaje.getNombre());
				estadisticas.incrementarZona();

				if (mensaje.getTipo() == MensajeDns.TIPO_A) {
					return mensaje.construirRespuestaA(datos, host.getIps(), host.getTtl(), true, esTcp);
				} else
					return mensaje.construirRespuestaVacia(datos, MensajeDns.RCOD_NOERROR, true); // Si el nombre existe
																									// pero no tiene
																									// ningún
																									// registro de ese
																									// tipo
																									// (por ejemplo de
																									// tipo
																									// AAAA)
			}

			if (zonas.perteneceAZona(mensaje.getNombre())) { // Es una de nuestras zonas, pero no existe ese nombre
				System.out.println("[ORIGEN: ZONA] En la zona local no exsiste el nombre: " + mensaje.getNombre());
				estadisticas.incrementarZona();
				return mensaje.construirRespuestaVacia(datos, MensajeDns.RCOD_NXDOMAIN, true);
			}
		}

		// Caché local

		byte[] respuestaCache = cache.obtener(mensaje.getNombre(), mensaje.getTipo(), mensaje.getClase());
		if (respuestaCache != null && (esTcp || respuestaCache.length <= LONG_MAX_UDP)) {
			System.out.println("[ORIGEN: CACHÉ] Acierto de caché para " + mensaje.getNombre());
			estadisticas.incrementarCache();
			return mensaje.adaptarRespuesta(respuestaCache); // Para sustituir el Id por el de la consulta
		}

		// Ahora hacemos el reenvio al dns externo

		byte[] respuestaExterna = reenviar(mensaje, datos, esTcp);
		if (respuestaExterna == null) {
			System.out.println("[ORIGEN: REENVÍO] ERROR, el dns externo no responde");
			estadisticas.incrementarError();
			return mensaje.construirRespuestaVacia(datos, MensajeDns.RCOD_SERVFAIL, false);
		} else {
			System.out.println("[ORIGEN: REENVÍO] Reenviando " + mensaje.getNombre());
			estadisticas.incrementarReenviadas();
			cache.guardar(mensaje.getNombre(), mensaje.getTipo(), mensaje.getClase(), respuestaExterna);
			return mensaje.adaptarRespuesta(respuestaExterna);
		}
	}

	private byte[] reenviarPorUDP(MensajeDns mensaje, byte[] datos) {
		byte[] consulta = mensaje.construirConsultaParaReenvio(datos);

		try (DatagramSocket socket = new DatagramSocket()) {
			socket.setSoTimeout(TIEMPO_MAX_EXTERNO_MS);
			socket.send(new DatagramPacket(consulta, consulta.length, dnsExterno));

			byte[] buffer = new byte[LONG_MAX_UDP];
			DatagramPacket paquete = new DatagramPacket(buffer, buffer.length);
			socket.receive(paquete);

			byte[] respuesta = Arrays.copyOf(buffer, paquete.getLength()); // Copiamos solo los bytes recibidos, no todo
																			// el buffer
			if (respuesta.length < 12 || !mensaje.mismoId(respuesta)) { // No es la respuesta a nuestra pregunta
				return null;
			} else
				return respuesta;

		} catch (SocketException e) {
			System.out.println("ERROR creando/accediendo al socker de la consulta dns externa");
			System.out.println(e.getMessage());
			return null;
		} catch (IOException e) {
			System.out.println("ERROR dns externo");
			System.out.println(e.getMessage());
			return null;
		}
	}

	public Estadisticas getEstadisticas() {
		return this.estadisticas;
	}

	public synchronized Zonas getZonas() {
		return zonas;
	}

	public synchronized Cache getCache() {
		return cache;
	}

	public synchronized Bloqueo getBloqueo() {
		return bloqueo;
	}

	private byte[] reenviar(MensajeDns mensaje, byte[] datos, boolean esTcp) {
		if (esTcp) {
			return reenviarPorTCP(mensaje, datos);
		}
		return reenviarPorUDP(mensaje, datos);
	}

	private byte[] reenviarPorTCP(MensajeDns mensaje, byte[] datos) {
		byte[] consulta = mensaje.construirConsultaParaReenvio(datos);

		try (Socket socket = new Socket()) {
			socket.connect(dnsExterno, TIEMPO_MAX_EXTERNO_MS);
			socket.setSoTimeout(TIEMPO_MAX_EXTERNO_MS);

			try (DataInputStream entrada = new DataInputStream(socket.getInputStream());
					DataOutputStream salida = new DataOutputStream(socket.getOutputStream())) {
				salida.writeShort(consulta.length);
				salida.write(consulta);
				salida.flush();

				int longitud = entrada.readUnsignedShort();
				if (longitud < 12) {
					return null;
				}

				byte[] respuesta = new byte[longitud];
				entrada.readFully(respuesta);

				if (!mensaje.mismoId(respuesta)) {
					return null;
				}

				return respuesta;
			}
		} catch (IOException e) {
			System.out.println("ERROR al reenviar por TCP al servidor DNS externo. " + e.getMessage());
			return null;
		}
	}
}
