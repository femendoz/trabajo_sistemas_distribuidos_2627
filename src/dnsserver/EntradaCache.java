package dnsserver;

public class EntradaCache {

	private final byte[] respuesta;
	private final long expiracionMs;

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
