package dnsserver;

//Representa un host de una zona: nombre, TTL y direcciones IPv4, almacenadas como cuatro octetos cada una.
public class Host {

	private final String nombre;
	private final int ttl;
	private final byte[][] ips;

	public Host(String nombre, int ttl, byte[][] ips) {
		this.nombre = nombre;
		this.ttl = ttl;
		this.ips = ips;
	}

	public String getNombre() {
		return this.nombre;
	}

	public int getTtl() {
		return this.ttl;
	}

	public byte[][] getIps() {
		return this.ips;
	}

	public String toString() {
		String host = nombre + " | ttl: " + this.ttl + " | ips: ";
		for (int i = 0; i < ips.length; i++) {
			if (i > 0) {
				host += ", ";
			}
			host += ipString(ips[i]);
		}
		return host;
	}

	private static String ipString(byte[] ip) {
		return ((ip[0] & 0xFF) + "." + (ip[1] & 0xFF) + "." + (ip[2] & 0xFF) + "." + (ip[3] & 0xFF));
	}
}
