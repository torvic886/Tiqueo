package com.tiqueo.configuracion.infra;

import java.io.IOException;
import java.security.KeyStore;

import org.apache.catalina.LifecycleException;
import org.apache.catalina.LifecycleState;
import org.apache.catalina.Service;
import org.apache.catalina.connector.Connector;
import org.apache.tomcat.util.net.SSLHostConfig;
import org.apache.tomcat.util.net.SSLHostConfigCertificate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.tomcat.TomcatWebServer;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import com.tiqueo.configuracion.config.AccesoProperties;

/**
 * Puerto HTTPS para la red local. Se abre y se cierra sin reiniciar Tiqueo; con el acceso apagado no hay ningún
 * puerto escuchando fuera de este equipo.
 */
@Component
public class ConectorRed {

    private static final Logger LOG = LoggerFactory.getLogger(ConectorRed.class);

    private final ApplicationContext contexto;
    private final AccesoProperties propiedades;
    private Connector conector;

    ConectorRed(ApplicationContext contexto, AccesoProperties propiedades) {
        this.contexto = contexto;
        this.propiedades = propiedades;
    }

    public synchronized boolean abierto() {
        return conector != null;
    }

    /** Puerto real; el configurado si está cerrado. */
    public synchronized int puerto() {
        return conector == null ? propiedades.puerto() : conector.getLocalPort();
    }

    /** Abre el puerto con ese certificado; si ya estaba abierto, lo vuelve a abrir. */
    public synchronized void abrir(KeyStore certificado) throws IOException {
        cerrar();
        Service servicio = servicio();
        Connector nuevo = crear(certificado, servicio.findConnectors()[0]);
        servicio.addConnector(nuevo);
        // Tomcat registra el error en lugar de lanzarlo.
        if (nuevo.getState() != LifecycleState.STARTED) {
            retirar(servicio, nuevo);
            throw new IOException("No se pudo abrir el puerto " + propiedades.puerto());
        }
        conector = nuevo;
        LOG.info("Acceso desde la red local abierto en el puerto {}", nuevo.getLocalPort());
    }

    public synchronized void cerrar() {
        if (conector != null) {
            retirar(servicio(), conector);
            conector = null;
            LOG.info("Acceso desde la red local cerrado");
        }
    }

    private Connector crear(KeyStore certificado, Connector principal) {
        Connector nuevo = new Connector("org.apache.coyote.http11.Http11NioProtocol");
        nuevo.setPort(propiedades.puerto());
        nuevo.setScheme("https");
        nuevo.setSecure(true);
        nuevo.setURIEncoding("UTF-8");
        nuevo.setXpoweredBy(false);
        nuevo.setProperty("address", propiedades.direccion());
        nuevo.setProperty("SSLEnabled", "true");
        // Igual que el puerto principal: deja llegar la respuesta "archivo muy grande".
        nuevo.setProperty("maxSwallowSize", String.valueOf(principal.getProperty("maxSwallowSize")));

        SSLHostConfig tls = new SSLHostConfig();
        tls.setProtocols("TLSv1.2+TLSv1.3");
        SSLHostConfigCertificate propio = new SSLHostConfigCertificate(tls, SSLHostConfigCertificate.Type.EC);
        propio.setCertificateKeystore(certificado);
        propio.setCertificateKeyAlias(Certificados.ALIAS);
        propio.setCertificateKeystorePassword(new String(Certificados.CLAVE_ALMACEN));
        tls.addCertificate(propio);
        nuevo.addSslHostConfig(tls);
        return nuevo;
    }

    private static void retirar(Service servicio, Connector conector) {
        servicio.removeConnector(conector);
        try {
            if (conector.getState() != LifecycleState.DESTROYED) {
                conector.destroy();
            }
        } catch (LifecycleException e) {
            LOG.warn("El puerto de la red local no se cerró limpiamente", e);
        }
    }

    private Service servicio() {
        if (contexto instanceof WebServerApplicationContext web
            && web.getWebServer() instanceof TomcatWebServer tomcat) {
            return tomcat.getTomcat().getService();
        }
        throw new IllegalStateException("Tiqueo no está corriendo sobre Tomcat");
    }
}
