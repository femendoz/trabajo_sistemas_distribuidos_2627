package dnsserver;

//Los contadores se comparten entre los hilos que procesan consultas
public class Estadisticas {

	private int totalConsultas, consultasZona, consultasCache, consultasReenviadas, consultasBloqueadas, consultasError;

	public Estadisticas() {
		this.totalConsultas = 0;
		this.consultasZona = 0;
		this.consultasCache = 0;
		this.consultasReenviadas = 0;
		this.consultasBloqueadas = 0;
		this.consultasError = 0;
	}

	public synchronized void incrementarTotal() {
		this.totalConsultas++;
	}

	public synchronized void incrementarZona() {
		this.consultasZona++;
	}

	public synchronized void incrementarCache() {
		this.consultasCache++;
	}

	public synchronized void incrementarReenviadas() {
		this.consultasReenviadas++;
	}

	public synchronized void incrementarBloqueadas() {
		this.consultasBloqueadas++;
	}

	public synchronized void incrementarError() {
		this.consultasError++;
	}

	public synchronized int getTotalConsultas() {
		return totalConsultas;
	}

	public synchronized int getConsultasZona() {
		return consultasZona;
	}

	public synchronized int getConsultasCache() {
		return consultasCache;
	}

	public synchronized int getConsultasReenviadas() {
		return consultasReenviadas;
	}

	public synchronized int getConsultasBloqueadas() {
		return consultasBloqueadas;
	}

	public synchronized int getConsultasError() {
		return consultasError;
	}

	public synchronized String toString() {
		return "ESTADÍSTICAS: \n" + "Total: " + this.totalConsultas + " | Zona: " + this.consultasZona + " | Caché: "
				+ this.consultasCache + "| Reenviadas: " + this.consultasReenviadas + " | Bloqueadas: "
				+ this.consultasBloqueadas + " | Error: " + this.consultasError;
	}

}
