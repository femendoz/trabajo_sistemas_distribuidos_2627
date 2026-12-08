package dnsserver;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

public class ManejadorClienteAdmin implements Runnable {
	private final Socket socket;
	private final ResolutorConsulta resolutor;
	private final String rutaFicheroZonas;

	public ManejadorClienteAdmin(Socket socket, ResolutorConsulta resolutor, String ruta) {
		this.socket = socket;
		this.resolutor = resolutor;
		this.rutaFicheroZonas = ruta;
	}

	@Override
	public void run() {
		try (BufferedReader entrada = new BufferedReader(
				new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
				PrintWriter salida = new PrintWriter(
						new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true)) {
			salida.println("--- CONSOLA DE ADMINISTRACIÓN ---");
			salida.println("Escribe HELP para ver la lista de comandos disponibles");

			String linea;
			while ((linea = entrada.readLine()) != null) {
				linea = linea.trim();
				if (linea.isEmpty()) {
					continue;
				}

				String[] partes = linea.split("\\s+", 2);
				String comando = partes[0].toUpperCase();
				String argumento;
				if (partes.length > 1) {
					argumento = partes[1].trim();
				} else
					argumento = "";

				// Cada línea recibida representa un comando. Las respuestas pueden ser
				// multilínea y terminan con un código que el cliente reconoce.
				switch (comando) {
				case "QUIT": {
					salida.println("220 FIN");

					return;
				}
				case "HELP": {
					salida.println("100 LISTA DE COMANDOS DISPONIBLES:");
					salida.println("STATS \t Muestra las estadísticas de resolución del servidor");
					salida.println("BLOCK <dominio> \t Bloquea un dominio");
					salida.println("UNBLOCK <dominio> \t Desbloquea un dominio");
					salida.println("FLUSH \t vacía la cahé del servidor");
					salida.println("RELOAD \t Recarga el fichero de zonas XML");
					salida.println("QUIT \t Cierra la conexión");
					salida.println("OK");

					break;
				}
				case "STATS": {
					salida.println("100 ESTADÍSTICAS");
					salida.println(this.resolutor.getEstadisticas().toString());
					salida.println("OK");

					break;
				}
				case "FLUSH": {
					resolutor.getCache().vaciar();
					salida.println("200 OK: Caché vaciada correctamente");

					break;
				}
				case "BLOCK": {
					if (argumento.isEmpty()) {
						salida.println("400 ERROR: Se debe especificar el dominio a bloquear");
					} else {
						boolean bloqueado = resolutor.getBloqueo().bloquear(argumento);
						if (bloqueado) {
							salida.println("200 OK: Dominio " + argumento + " bloqueado");
						} else
							salida.println("401 AVISO: El dominio " + argumento + " ya estaba bloqueado");
					}

					break;
				}
				case "UNBLOCK": {
					if (argumento.isEmpty()) {
						salida.println("400 ERROR: Se debe especificar el dominio a desbloquear");
					} else {
						boolean desbloqueado = resolutor.getBloqueo().desbloquear(argumento);
						if (desbloqueado) {
							salida.println("200 OK: Dominio " + argumento + " desbloqueado");
						} else
							salida.println("401 AVISO: El dominio " + argumento + " no estaba bloqueado");
					}

					break;
				}
				case "RELOAD": {
					try {
						resolutor.getZonas().recargarZonas(new File(this.rutaFicheroZonas));
						salida.println("200 OK: Fichero de zonas XML recargado");
					} catch (Exception e) {
						salida.println("500 ERROR al cargar el fichero de zonas xml. " + e.getMessage());
					}
					break;
				}
				default:
					salida.println("404 ERROR: Comando desconocido. Para obtener ayuda, escribe HELP");
					break;
				}
			}

		} catch (IOException e) {
			System.out.println("[ADMINISTRACIÓN TCP] Conexión cerrada. " + e.getMessage());
		} finally {
			try {
				if (socket != null) {
					socket.close();
				}
			} catch (IOException e) {
				System.out.println(e.getMessage());
			}
			System.out.println("[ADMINISTRACIÓN TCP] Cliente desconectado");
		}

	}

}
