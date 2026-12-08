package dnsserver;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class Bloqueo {
	private final List<String> dominiosBloqueados;

	public Bloqueo(File fichero) {
		this.dominiosBloqueados = new ArrayList<>();
		cargarFichero(fichero);
	}

	private void cargarFichero(File fichero) {
		if (!fichero.exists()) {
			System.out.println("AVISO Fichero de dominios bloqueados (" + fichero.getPath()
					+ ") no encontrado: La lista será vacía");
		}
		try (BufferedReader br = new BufferedReader(new FileReader(fichero))) {
			String linea;
			while ((linea = br.readLine()) != null) {
				linea = linea.trim().toLowerCase();

				// Ignoramos líneas en blanco y que empiecen por #
				if (linea.length() > 0 && !linea.startsWith("#")) {
					dominiosBloqueados.add(linea);
				}
			}
			System.out.println("Lista de dominios bloqueados cargado (" + dominiosBloqueados.size() + " dominios)");

		} catch (FileNotFoundException e) {
			throw new IllegalArgumentException(
					"ERROR, no existe el fichero " + fichero.getPath() + ". " + e.getMessage());
		} catch (IOException e) {
			throw new IllegalArgumentException("ERROR al leer el fichero " + fichero.getPath() + ". " + e.getMessage());
		}

	}

	// Considera bloqueado tanto el dominio exacto como sus subdominios.
	public synchronized boolean estaBloqueado(String nombre) {
		if (nombre == null) {
			return false;
		}

		String nombreDom = nombre.trim().toLowerCase();
		for (String dominio : dominiosBloqueados) {
			if (nombreDom.equals(dominio) || nombreDom.endsWith("." + dominio)) {
				return true;
			}
		}

		return false;
	}

	public synchronized List<String> getDominiosBloqueados() {
		return dominiosBloqueados;
	}

	// Devuelve true si el dominio pasado como parámetro es no vacío y no está ya
	// bloqueado, entonces lo bloquea. False en otro caso
	public synchronized boolean bloquear(String dominio) {
		if (dominio == null || dominio.trim().isEmpty()) {
			return false;
		}

		String dominioNormalizado = dominio.trim().toLowerCase();
		if (!dominiosBloqueados.contains(dominioNormalizado)) {
			dominiosBloqueados.add(dominioNormalizado);
			return true;
		}

		return false;
	}

	public synchronized boolean desbloquear(String dominio) {
		if (dominio == null || dominio.trim().isEmpty()) {
			return false;
		}
		String dominioNormalizado = dominio.trim().toLowerCase();
		return dominiosBloqueados.remove(dominioNormalizado);
	}

}
