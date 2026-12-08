package dnsserver;

public class EntradaCache {

	private final byte[] respuesta;
	private final long expiracionMs;

	// La validez se calcula con el TTL de la caché, independientemente del TTL que
	// incluyan los registros almacenados.
	public EntradaCache(byte[] respuesta, int ttlSegundos) {
		this.respuesta = respuesta;
		this.expiracionMs = System.currentTimeMillis() + (ttlSegundos * 1000L);
	}

	public boolean esValida() {
		return System.currentTimeMillis() < this.expiracionMs;
	}

	public byte[] getRespuesta() {
		return this.respuesta;
	}

}
