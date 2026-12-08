package dnsserver;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;

public class ServidorTcp implements Runnable {
	private static final int PUERTO_TCP = 5300;

	private final ResolutorConsulta resolutor;
	private final ExecutorService pool;

	public ServidorTcp(ResolutorConsulta resolutorConsulta, ExecutorService pool) {
		this.resolutor = resolutorConsulta;
		this.pool = pool;
	}

	@Override
	public void run() {
		try (ServerSocket serverSocket = new ServerSocket(PUERTO_TCP)) {
			System.out.println("Servidor DNS TCP escuchando en el puerto " + PUERTO_TCP);

			while (!serverSocket.isClosed()) {
				Socket socketCliente = serverSocket.accept();

				pool.execute(new ManejadorClienteTcp(socketCliente, resolutor));
			}
		} catch (IOException e) {
			System.out.println("ERROR en el servidor DNS TCP. " + e.getMessage());
		}

	}

}
