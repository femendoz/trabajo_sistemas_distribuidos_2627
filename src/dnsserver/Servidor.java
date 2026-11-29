package dnsserver;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.SocketException;

public class Servidor {

	// CONSTANTES
	
	private static final int PUERTO = 5300;
	private static final int LONG_MAX_UDP = 512;	// Tamaño máximo de mensaje DNS por UDP
	private static final int LONG_CABECERA_DNS = 12; // La cabecera DNS son 6 campos de 2 bytes
	
	public static void main(String[] args) {
		try(DatagramSocket datagramSocket = new DatagramSocket(PUERTO)){
			System.out.println("Esuchando UDP en el puerto: " + PUERTO);
			atenderPeticion(datagramSocket);
		} 
		catch (SocketException e) {
			System.out.println("ERROR al abrir el puerto " + PUERTO);
			System.out.println(e.getMessage());
			e.printStackTrace();
		}
	}
	
	private static void atenderPeticion(DatagramSocket socket) {
		while(!socket.isClosed()) {
			try {
				byte[] buffer = new byte[LONG_MAX_UDP];
				DatagramPacket paqueteUDPCliente = new DatagramPacket(buffer, buffer.length);
				socket.receive(paqueteUDPCliente);
				
				System.out.println("========================\n" + 
						"Recibidos " + paqueteUDPCliente.getLength() + " bytes desde " + 
						paqueteUDPCliente.getAddress().getHostAddress() + ":" + paqueteUDPCliente.getPort());
				System.out.print(traduccionHex(paqueteUDPCliente.getData(), paqueteUDPCliente.getLength()));
				
				if(paqueteUDPCliente.getLength() < LONG_CABECERA_DNS) {
					System.out.println("DATAGRAMA DESCARTADO (solo tiene " + paqueteUDPCliente.getLength() + " bytes");
				}
				else {
					int id = leerDosBytes(paqueteUDPCliente.getData(), 0);
					System.out.println("ID = " + id);
				}
			} catch (IOException e) {
				if(!socket.isClosed()) {
					System.out.println("ERROR al recibir un datagrama");
					System.out.println(e.getMessage());
				}
				e.printStackTrace();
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
					hex += String.format("%02x ", sinSigno); // Escribo el byte en hex, con un espacio al final (para separar los caracteres)
					// Si el caracter es imprimible lo muestro, y si no, escribo "."
					if (sinSigno >= 32 && sinSigno < 127) {
						ascii += (char) sinSigno;
					} else ascii += ".";
				} else hex += "   ";
			}
			
			resultado += String.format("%04x ", contLinea) + hex + " " + ascii + "\n";
		}
		
		return resultado;
	}
	
	private static int leerDosBytes(byte[] datos, int posicion) {
		int primero = datos[posicion] & 0xFF; // Convierto el byte con signo a byte sin signo
		int segundo = datos[posicion + 1] & 0xFF;
		
		return primero * 256 + segundo;
	}
}
