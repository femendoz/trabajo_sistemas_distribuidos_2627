package dnsserver;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.net.SocketTimeoutException;

public class ManejadorClienteTcp implements Runnable {
	private final Socket socket;
	private final ResolutorConsulta resolutor;

	private static final int TIMEOUT_INACTIVIDAD_MS = 5000;

	public ManejadorClienteTcp(Socket socket, ResolutorConsulta resolutor) {
		this.socket = socket;
		this.resolutor = resolutor;
	}

	@Override
	public void run() {
		try (DataInputStream entrada = new DataInputStream(socket.getInputStream());
				DataOutputStream salida = new DataOutputStream(socket.getOutputStream())) {
			// El timeout limita cuánto puede quedar bloqueada una lectura esperando datos
			// del cliente.
			socket.setSoTimeout(TIMEOUT_INACTIVIDAD_MS);

			// DNS sobre TCP antepone a cada mensaje su longitud en dos bytes. Una conexión
			// puede transportar varias consultas consecutivas.
			while (!socket.isClosed()) {
				int longMensaje;
				try {
					longMensaje = entrada.readUnsignedShort(); // Dos primertos bytes -> longitud del mensaje
				} catch (IOException e) {
					break;
				}

				if (longMensaje <= 0) {
					break;
				}

				// Leemos la cantidad de bytes indicada
				byte[] bufferConsulta = new byte[longMensaje];
				entrada.readFully(bufferConsulta);

				// Resolvemos la consulta
				byte[] respuesta = resolutor.resolver(bufferConsulta, bufferConsulta.length, true);

				// Emviamos la respuesta
				if (respuesta != null) {
					escribirRespuesta(respuesta, salida);
				}
			}

		} catch (SocketTimeoutException e) {
			System.out.println("Cierre por inactividad. " + e.getMessage());
		} catch (IOException e) {
			System.out.println("ERROR lectura/escritura o desconeción. " + e.getMessage());
		} finally {
			try {
				if (socket != null) {
					socket.close();
				}
			} catch (IOException e) {
				// TODO: handle exception
			}
		}

	}

	private synchronized void escribirRespuesta(byte[] respuesta, DataOutputStream salida) throws IOException {
		salida.writeShort(respuesta.length);
		salida.write(respuesta);
		salida.flush();
	}

}
