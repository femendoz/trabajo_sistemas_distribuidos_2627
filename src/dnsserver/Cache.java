package dnsserver;

import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.ConcurrentHashMap;

public class Cache {

	private final int ttlSegundos;
	private final Timer timerPurga;
	private final ConcurrentHashMap<String, EntradaCache> mapaCache;

	public Cache(int ttlSegundos, int intervaloPurgaSegundos) {
		this.ttlSegundos = ttlSegundos;

		this.timerPurga = new Timer("PurgaCacheDns", true);
		this.timerPurga.scheduleAtFixedRate(new TimerTask() {
			@Override
			public void run() {
				purgarExpirados();
			}
		}, intervaloPurgaSegundos * 1000L, intervaloPurgaSegundos * 1000L);

		this.mapaCache = new ConcurrentHashMap<String, EntradaCache>();
	}

	// La identidad de una entrada depende del nombre, el tipo y la clase DNS.
	private String crearClave(String nombre, int tipo, int clase) {
		return nombre.toLowerCase() + ":" + tipo + ":" + clase;
	}

	public byte[] obtener(String nombre, int tipo, int clase) {
		String clave = crearClave(nombre, tipo, clase);
		EntradaCache entrada = mapaCache.get(clave);

		if (entrada != null) {
			if (entrada.esValida()) {
				return entrada.getRespuesta();
			} else
				mapaCache.remove(clave); // Eliminamos las entradas que estén caducadas
		}
		return null;
	}

	// Solo se almacenan respuestas NOERROR completas; las respuestas truncadas no
	// se guardan para evitar tener en caché resultados incompletos.
	public void guardar(String nombre, int tipo, int clase, byte[] respuestaExterna) {
		if (respuestaExterna == null || respuestaExterna.length < 12) {
			return;
		}

		// Leemos los flags de la cabecera dns (bytes 2 y 3)
		int primero = respuestaExterna[2] & 0xFF;
		int segundo = respuestaExterna[3] & 0xFF;
		int flags = primero * 256 + segundo;

		// Los últimos 4 bits representan el código de respuesta (RCODE)
		int rCod = flags % 16;
		boolean truncado = ((flags / 512) % 2) == 1; // Bit 9 -> respuesta truncada

		// No guardamos errores ni paquetes que hayan sido truncados
		if (rCod != MensajeDns.RCOD_NOERROR || truncado) {
			return;
		}

		String clave = crearClave(nombre, tipo, clase);
		mapaCache.put(clave, new EntradaCache(respuestaExterna, ttlSegundos));
	}

	private void purgarExpirados() {
		int numEliminados = 0;
		for (String clave : mapaCache.keySet()) {
			EntradaCache entrada = mapaCache.get(clave);
			if (entrada != null && !entrada.esValida()) {
				if (mapaCache.remove(clave) != null) {
					numEliminados++;
				}
			}
		}

		if (numEliminados > 0) {
			System.out.println("[CACHÉ] Se han eliminado " + numEliminados + " entradas expiradas.");
		}
	}

	public void cerrar() {
		timerPurga.cancel();
	}

	public void vaciar() {
		mapaCache.clear();
		System.out.println("[CACHÉ] Caché vaciada.");
	}
}
