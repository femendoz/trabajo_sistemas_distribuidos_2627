package dnsserver;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

public class ClienteAdmin {
	private static final String HOST_POR_DEFECTO = "127.0.0.1";
	private static final int PUERTO_POR_DEFECTO = 5335;

	public static void main(String[] args) {
		String host;
		int puerto;

		if (args.length > 0) {
			host = args[0];
		} else
			host = HOST_POR_DEFECTO;

		if (args.length > 1) {
			puerto = Integer.parseInt(args[1]);
		} else
			puerto = PUERTO_POR_DEFECTO;

		System.out.println("Conectado a la consola de administración dns en " + host + ":" + puerto);

		try (Socket socket = new Socket(host, puerto);
				BufferedReader entrada = new BufferedReader(
						new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
				PrintWriter salida = new PrintWriter(
						new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
				BufferedReader teclado = new BufferedReader(new InputStreamReader(System.in))) {
			// Leemos los dos mensajes iniciales al entrar en el servidor
			System.out.println(entrada.readLine());
			System.out.println(entrada.readLine());

			// Mostramos prompt
			System.out.print("\nadmin> ");

			String comando;

			while ((comando = teclado.readLine()) != null) {
				comando = comando.trim();
				if (comando.isEmpty()) {
					System.out.print("admin> ");
					continue;
				}

				// Enviamos el comando
				salida.println(comando);

				// Leemos la respuesta del servidor
				String respuesta;
				// Las respuestas pueden ocupar varias líneas. Los códigos finales indican que
				// el servidor ha terminado la resupuesta.
				while ((respuesta = entrada.readLine()) != null) {
					if (respuesta.equals("OK") || respuesta.startsWith("200") || respuesta.startsWith("220")
							|| respuesta.startsWith("400") || respuesta.startsWith("401") || respuesta.startsWith("404")
							|| respuesta.startsWith("500")) {
						System.out.println(respuesta);
						break;
					}

					System.out.println(respuesta);
				}

				if (comando.equalsIgnoreCase("QUIT")) {
					break;
				}

				System.out.print("\nadmin> ");
			}

		} catch (IOException e) {
			System.out.println("ERROR en la conexión. " + e.getMessage());
		}
	}
}
