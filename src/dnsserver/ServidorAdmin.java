package dnsserver;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.UnknownHostException;

public class ServidorAdmin implements Runnable {

	private static final int PUERTO_SERVER_ADMIN = 5335;
	private final ResolutorConsulta resolutor;
	private final String rutaFicheroZonas;

	public ServidorAdmin(ResolutorConsulta resolutor, String ruta) {
		this.resolutor = resolutor;
		this.rutaFicheroZonas = ruta;
	}

	@Override
	public void run() {
		try (ServerSocket serverSocket = new ServerSocket(PUERTO_SERVER_ADMIN, 50,
				InetAddress.getByName("127.0.0.1"))) {
			System.out.println("[ADMINISTRACIÓN TCP] Escuchando en 127.0.0.1:" + PUERTO_SERVER_ADMIN);

			while (!serverSocket.isClosed()) {
				Socket socketCliente = serverSocket.accept();
				System.out
						.println("[ADMINISTRACIÓN TCP] Nueva conexión desde " + socketCliente.getRemoteSocketAddress());

				new Thread(new ManejadorClienteAdmin(socketCliente, this.resolutor, this.rutaFicheroZonas)).start();
			}

		} catch (UnknownHostException e) {
			System.out.println("[ADMINISTRACIÓN TCP] ERROR " + e.getMessage());
		} catch (IOException e) {
			System.out.println("[ADMINISTRACIÓN TCP] ERROR " + e.getMessage());
		}

	}

}
