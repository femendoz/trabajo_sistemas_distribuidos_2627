package dnsserver;

import java.io.File;
import java.io.IOException;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

public class Zonas {

	private int numZonas;
	private int numHosts;
	
	public Zonas(File fichero) {
		Document doc = parsear(fichero);
		
		Element raiz = doc.getDocumentElement();
		// Si el nodo raíz no es <zonas> no continuamos
		if(!raiz.getNodeName().equals("zonas")) {
			throw new IllegalArgumentException("El elemento raíz de" + fichero + " tiene que ser <zonas>, pero es <" + raiz.getNodeName() + ">");
		}
		
		numZonas = contarHijos(raiz, "zona");
		if(numZonas == 0) {
			throw new IllegalArgumentException("No hay  ninguna zona en el XML " + fichero);
		}
		
		NodeList zonas = raiz.getElementsByTagName("zona");
		for(int i = 0; i < zonas.getLength(); i++) {
			Element zona = (Element) zonas.item(i);
			if(zona.getAttribute("dominio").trim().length() == 0) {
				throw new IllegalArgumentException("Hay alguna <zona> en " + fichero + " sin el atributo dominio");
			}
			
			numHosts = contarHijos(zona, "host");
			
			NodeList hosts = zona.getElementsByTagName("host");
			for(i = 0; i < hosts.getLength(); i++) {
				Element host = (Element) hosts.item(i);
				String nombre = host.getAttribute("nombre").trim();
				if(nombre.isEmpty()) {
					throw new IllegalArgumentException("Hay un <host> en " + fichero + " sin el atrinuto nombre");
				}
				if(contarHijos(host, "ip") == 0) {
					throw new IllegalArgumentException("El host " + nombre + " de " + fichero + "mp tiene asociada ninguna <ip>");
				}
			}
		}
	}

	private Document parsear(File fichero) {
		try {
			DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
			DocumentBuilder db = dbf.newDocumentBuilder();
			return db.parse(fichero);
		} catch(ParserConfigurationException e) {
			throw new IllegalArgumentException("ERROR al crear el lector del XML: " + e.getLocalizedMessage());
		} catch(org.xml.sax.SAXParseException e) {
				throw new IllegalArgumentException("ERROR Fichero XML (" + fichero +") mal formado. Línea: " + e.getLineNumber() + ". " + e.getMessage());
			} catch (SAXException e) {
				throw new IllegalArgumentException("ERROR en fichero " + fichero + ". " + e.getMessage());
		} catch(IOException e) {
			throw new IllegalArgumentException("ERROR no se puedo leer " + fichero + ". " + e.getMessage());
		}
	}
	
	private int contarHijos(Element padre, String string) {
		int num = 0;
		NodeList hijos = padre.getChildNodes();
			for(int i = 0; i < hijos.getLength(); i++) {
				Node hijo = hijos.item(i);
				if(hijo.getNodeType() == Node.ELEMENT_NODE) {
					if(hijo.getNodeName().equals(string)) {
						num++;
					}
			}
		}
			return num;
	}
	
	public int getNumZonas() {
		return numZonas;
	}
	
	public int getNumHosts() {
		return numHosts;
	}

}
