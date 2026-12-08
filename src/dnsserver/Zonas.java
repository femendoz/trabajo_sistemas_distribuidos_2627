package dnsserver;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

public class Zonas {

	private int TTL_POR_DEFECTO = 60;
	private Map<String, Host> hosts = new HashMap<String, Host>();
	private List<String> dominios = new ArrayList<String>();

	public Zonas(File fichero) {
		Document doc = parsear(fichero);

		Element raiz = doc.getDocumentElement();
		// Si el nodo raíz no es <zonas> no continuamos
		if (!raiz.getNodeName().equals("zonas")) {
			throw new IllegalArgumentException(
					"El elemento raíz de" + fichero + " tiene que ser <zonas>, pero es <" + raiz.getNodeName() + ">");
		}
		if (contarHijos(raiz, "zona") == 0) {
			throw new IllegalArgumentException("No hay ninguna <zona> en " + fichero);
		}

		NodeList zonasXml = raiz.getElementsByTagName("zona");
		for (int i = 0; i < zonasXml.getLength(); i++) {
			Element zona = (Element) zonasXml.item(i);
			String dominio = zona.getAttribute("dominio").trim().toLowerCase();
			if (dominio.length() == 0) {
				throw new IllegalArgumentException("Hay alguna <zona> en " + fichero + " sin el atributo dominio");
			}
			dominios.add(dominio);

			NodeList hostsXml = zona.getElementsByTagName("host");
			for (int j = 0; j < hostsXml.getLength(); j++) {
				Host host = leerHost((Element) hostsXml.item(j), dominio);
				if (hosts.containsKey(host.getNombre())) {
					throw new IllegalArgumentException("Host " + host.getNombre() + " repetido en " + fichero);
				}
				hosts.put(host.getNombre(), host);
			}
		}
	}

	private Document parsear(File fichero) {
		try {
			DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
			dbf.setValidating(true);
			DocumentBuilder db = dbf.newDocumentBuilder();
			return db.parse(fichero);
		} catch (ParserConfigurationException e) {
			throw new IllegalArgumentException("ERROR al crear el lector del XML: " + e.getLocalizedMessage());
		} catch (org.xml.sax.SAXParseException e) {
			throw new IllegalArgumentException("ERROR Fichero XML (" + fichero + ") mal formado. Línea: "
					+ e.getLineNumber() + ". " + e.getMessage());
		} catch (SAXException e) {
			throw new IllegalArgumentException("ERROR en fichero " + fichero + ". " + e.getMessage());
		} catch (IOException e) {
			throw new IllegalArgumentException("ERROR no se puedo leer " + fichero + ". " + e.getMessage());
		}
	}

	private int contarHijos(Element padre, String string) {
		int num = 0;
		NodeList hijos = padre.getChildNodes();
		for (int i = 0; i < hijos.getLength(); i++) {
			Node hijo = hijos.item(i);
			if (hijo.getNodeType() == Node.ELEMENT_NODE) {
				if (hijo.getNodeName().equals(string)) {
					num++;
				}
			}
		}
		return num;
	}

	public int getNumZonas() {
		return dominios.size();
	}

	public int getNumHosts() {
		return hosts.size();
	}

	public Host buscar(String nombre) {
		return hosts.get(nombre);
	}

	private Host leerHost(Element hostXml, String dominio) {
		String nombre = hostXml.getAttribute("nombre").trim().toLowerCase();
		if (nombre.length() == 0) {
			throw new IllegalArgumentException("Hay un <host> sin el atributo nombre (en la zona " + dominio + ")");
		}

		if (!perteneceAlDominio(nombre, dominio)) {
			throw new IllegalArgumentException("El host " + nombre + " no pertenece a la zona " + dominio);
		}

		int ttl = leerTtl(hostXml.getAttribute("ttl"), nombre);

		if (contarHijos(hostXml, "ip") == 0) {
			throw new IllegalArgumentException("El host " + nombre + "no tiene ninguna <ip>");
		}
		NodeList ipsXml = hostXml.getElementsByTagName("ip");
		byte[][] ips = new byte[ipsXml.getLength()][];
		for (int i = 0; i < ips.length; i++) {
			ips[i] = leerIp(ipsXml.item(i).getTextContent().trim(), nombre);
		}
		return new Host(nombre, ttl, ips);
	}

	private int leerTtl(String segundos, String host) {
		if (segundos.trim().length() == 0) {
			return TTL_POR_DEFECTO;
		} else {
			int ttl;
			try {
				ttl = Integer.parseInt(segundos.trim());
			} catch (NumberFormatException e) {
				throw new IllegalArgumentException("El ttl de " + host + "no es un número (" + segundos + ")");
			}
			if (ttl < 0) {
				throw new IllegalArgumentException("El ttl de " + host + " tiene que ser un entero no negativo");
			}
			return ttl;
		}
	}

	private byte[] leerIp(String ipTexto, String host) {
		String[] octetos = ipTexto.split("\\.");
		if (octetos.length != 4 || ipTexto.endsWith(".")) {
			throw new IllegalArgumentException("Ip no válida en " + host + "(" + ipTexto + ")");
		}

		byte[] ip = new byte[4];
		int valor;
		for (int i = 0; i < 4; i++) {
			try {
				valor = Integer.parseInt(octetos[i]);
			} catch (NumberFormatException e) {
				throw new IllegalArgumentException("Ip no válida en " + host + "(" + ipTexto + ")");
			}
			if (valor < 0 || valor > 255) {
				throw new IllegalArgumentException("Ip no válida en " + host + "(" + ipTexto + ")");
			}

			ip[i] = (byte) valor;
		}
		return ip;
	}

	private boolean perteneceAlDominio(String nombre, String dominio) {
		return nombre.equals(dominio) || nombre.endsWith("." + dominio);
	}

	public boolean perteneceAZona(String nombre) {
		for (String dominio : dominios) {
			if (perteneceAlDominio(nombre, dominio)) {
				return true;
			}
		}
		return false;
	}

	public String toString() {
		String zonas = "";
		for (Host host : hosts.values()) {
			zonas += host + "\n";
		}
		return zonas;
	}

	// La recarga se prepara en colecciones temporales y solo sustituye las actuales
	// después de validar todo el XML; así se evita una carga parcial.
	public synchronized void recargarZonas(File fichero) {
		Document doc = parsear(fichero);
		Element raiz = doc.getDocumentElement();

		if (!raiz.getNodeName().equals("zonas")) {
			throw new IllegalArgumentException(
					"El elemento raiz del xml " + fichero.getPath() + " tiene que ser <zonas>");
		}
		if (contarHijos(raiz, "zona") == 0) {
			throw new IllegalArgumentException("No hay ninguna <zona> en " + fichero.getPath());
		}

		Map<String, Host> nuevosHosts = new HashMap<>();
		List<String> nuevosDominios = new ArrayList<>();

		NodeList zonasXml = raiz.getElementsByTagName("zona");
		for (int i = 0; i < zonasXml.getLength(); i++) {
			Element zona = (Element) zonasXml.item(i);
			String dominio = zona.getAttribute("dominio").trim().toLowerCase();
			nuevosDominios.add(dominio);

			NodeList hostsXml = zona.getElementsByTagName("host");
			for (int j = 0; j < hostsXml.getLength(); j++) {
				Host host = leerHost((Element) hostsXml.item(j), dominio);
				if (nuevosHosts.containsKey(host.getNombre())) {
					throw new IllegalArgumentException(
							"El host " + host.getNombre() + " está repetido en " + fichero.getPath());
				}
				nuevosHosts.put(host.getNombre(), host);
			}
		}

		hosts = nuevosHosts;
		this.dominios = nuevosDominios;
		System.out.println("[RECARGA ZONAS] Zonas recargadas desde " + fichero.getPath());
	}
}
