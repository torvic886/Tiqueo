package com.tiqueo.configuracion.infra;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.security.spec.ECGenParameterSpec;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x500.X500NameBuilder;
import org.bouncycastle.asn1.x500.style.BCStyle;
import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.ExtendedKeyUsage;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.GeneralName;
import org.bouncycastle.asn1.x509.GeneralNames;
import org.bouncycastle.asn1.x509.GeneralSubtree;
import org.bouncycastle.asn1.x509.KeyPurposeId;
import org.bouncycastle.asn1.x509.KeyUsage;
import org.bouncycastle.asn1.x509.NameConstraints;
import org.bouncycastle.cert.CertIOException;
import org.bouncycastle.cert.X509v3CertificateBuilder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.OperatorCreationException;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.springframework.stereotype.Component;

import com.tiqueo.compartido.ArchivoPrivado;
import com.tiqueo.configuracion.config.AccesoProperties;

/**
 * Autoridad de certificación propia de este equipo y certificado del servidor (D-37).
 *
 * <p>La clave de la autoridad se queda en este equipo, legible solo por la cuenta de Tiqueo. Además, la autoridad
 * solo puede certificar direcciones de redes privadas y nombres {@code .local}: aunque alguien robara la clave, no
 * serviría para suplantar un banco ante los celulares que la instalaron.
 */
@Component
public class Certificados {

    static final String ALIAS = "tiqueo";
    /** El archivo se protege con los permisos de Windows; PKCS#12 exige una contraseña, pero no es un secreto. */
    static final char[] CLAVE_ALMACEN = "tiqueo".toCharArray();

    private static final String ARCHIVO = "tiqueo-ca.p12";
    private static final String FIRMA = "SHA256withECDSA";
    private static final Duration VIGENCIA_AUTORIDAD = Duration.ofDays(3650);
    /** Los iPhone rechazan certificados de servidor de más de 825 días. */
    private static final Duration VIGENCIA_SERVIDOR = Duration.ofDays(397);
    private static final Duration MARGEN_RELOJ = Duration.ofDays(1);
    private static final List<String> REDES_PRIVADAS = List.of("10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16",
        "127.0.0.0/8");

    private final Path carpeta;
    private final SecureRandom azar = new SecureRandom();

    Certificados(AccesoProperties propiedades) {
        this.carpeta = Path.of(propiedades.carpeta()).toAbsolutePath().normalize();
    }

    private record Autoridad(PrivateKey clave, X509Certificate certificado) {
    }

    /** Certificado del servidor con su clave, listo para Tomcat, y hasta cuándo sirve. */
    public record Servidor(KeyStore almacen, Instant vence) {
    }

    /** Certificado de la autoridad que se instala en los celulares; vacío si todavía no se ha creado. */
    public Optional<X509Certificate> autoridad() throws IOException, GeneralSecurityException {
        return Files.exists(archivo()) ? Optional.of(cargar().certificado()) : Optional.empty();
    }

    /** Emite un certificado para las direcciones actuales; crea la autoridad la primera vez. */
    public Servidor emitir(String equipo, Collection<String> direcciones, Collection<String> nombres)
            throws IOException, GeneralSecurityException {
        Autoridad autoridad = Files.exists(archivo()) ? cargar() : crear(equipo);
        List<GeneralName> alternativos = new ArrayList<>();
        direcciones.forEach(ip -> alternativos.add(new GeneralName(GeneralName.iPAddress, ip)));
        nombres.forEach(nombre -> alternativos.add(new GeneralName(GeneralName.dNSName, nombre)));

        KeyPair par = generarPar();
        Instant ahora = Instant.now();
        Instant vence = ahora.plus(VIGENCIA_SERVIDOR);
        Instant venceAutoridad = autoridad.certificado().getNotAfter().toInstant();
        if (vence.isAfter(venceAutoridad)) {
            vence = venceAutoridad;
        }
        X500Name emisor = X500Name.getInstance(autoridad.certificado().getSubjectX500Principal().getEncoded());
        X509v3CertificateBuilder datos = new JcaX509v3CertificateBuilder(emisor, serie(),
            Date.from(ahora.minus(MARGEN_RELOJ)), Date.from(vence), nombre("Tiqueo"), par.getPublic());
        JcaX509ExtensionUtils utiles = new JcaX509ExtensionUtils();
        datos.addExtension(Extension.basicConstraints, true, new BasicConstraints(false));
        datos.addExtension(Extension.keyUsage, true, new KeyUsage(KeyUsage.digitalSignature));
        datos.addExtension(Extension.extendedKeyUsage, false, new ExtendedKeyUsage(KeyPurposeId.id_kp_serverAuth));
        datos.addExtension(Extension.subjectAlternativeName, false,
            new GeneralNames(alternativos.toArray(GeneralName[]::new)));
        datos.addExtension(Extension.authorityKeyIdentifier, false,
            utiles.createAuthorityKeyIdentifier(autoridad.certificado()));
        datos.addExtension(Extension.subjectKeyIdentifier, false, utiles.createSubjectKeyIdentifier(par.getPublic()));

        KeyStore almacen = almacenVacio();
        almacen.setKeyEntry(ALIAS, par.getPrivate(), CLAVE_ALMACEN,
            new Certificate[] {firmar(datos, autoridad.clave()), autoridad.certificado()});
        return new Servidor(almacen, vence);
    }

    /** Huella SHA-256, para comparar la que muestra el celular con la de este equipo. */
    public static String huella(X509Certificate certificado) throws GeneralSecurityException {
        return HexFormat.ofDelimiter(":").withUpperCase()
            .formatHex(MessageDigest.getInstance("SHA-256").digest(certificado.getEncoded()));
    }

    private Autoridad crear(String equipo) throws IOException, GeneralSecurityException {
        KeyPair par = generarPar();
        Instant ahora = Instant.now();
        X500Name nombre = nombre("Tiqueo - " + equipo);
        X509v3CertificateBuilder datos = new JcaX509v3CertificateBuilder(nombre, serie(),
            Date.from(ahora.minus(MARGEN_RELOJ)), Date.from(ahora.plus(VIGENCIA_AUTORIDAD)), nombre, par.getPublic());
        List<GeneralSubtree> permitidos = new ArrayList<>();
        REDES_PRIVADAS.forEach(red -> permitidos.add(new GeneralSubtree(new GeneralName(GeneralName.iPAddress, red))));
        permitidos.add(new GeneralSubtree(new GeneralName(GeneralName.dNSName, "local")));
        datos.addExtension(Extension.basicConstraints, true, new BasicConstraints(0));
        datos.addExtension(Extension.keyUsage, true, new KeyUsage(KeyUsage.keyCertSign | KeyUsage.cRLSign));
        datos.addExtension(Extension.nameConstraints, true,
            new NameConstraints(permitidos.toArray(GeneralSubtree[]::new), null));
        datos.addExtension(Extension.subjectKeyIdentifier, false,
            new JcaX509ExtensionUtils().createSubjectKeyIdentifier(par.getPublic()));
        X509Certificate certificado = firmar(datos, par.getPrivate());

        KeyStore almacen = almacenVacio();
        almacen.setKeyEntry(ALIAS, par.getPrivate(), CLAVE_ALMACEN, new Certificate[] {certificado});
        guardar(almacen);
        return new Autoridad(par.getPrivate(), certificado);
    }

    private void guardar(KeyStore almacen) throws IOException, GeneralSecurityException {
        Path parcial = carpeta.resolve(ARCHIVO + ".parcial");
        ArchivoPrivado.crear(parcial);
        try (OutputStream salida = Files.newOutputStream(parcial)) {
            almacen.store(salida, CLAVE_ALMACEN);
        }
        Files.move(parcial, archivo(), StandardCopyOption.ATOMIC_MOVE);
    }

    private Autoridad cargar() throws IOException, GeneralSecurityException {
        KeyStore almacen = KeyStore.getInstance("PKCS12");
        try (InputStream entrada = Files.newInputStream(archivo())) {
            almacen.load(entrada, CLAVE_ALMACEN);
        }
        if (almacen.getKey(ALIAS, CLAVE_ALMACEN) instanceof PrivateKey clave
            && almacen.getCertificate(ALIAS) instanceof X509Certificate certificado) {
            return new Autoridad(clave, certificado);
        }
        throw new IOException("El archivo " + ARCHIVO + " no contiene la autoridad de Tiqueo");
    }

    private Path archivo() {
        return carpeta.resolve(ARCHIVO);
    }

    private static KeyStore almacenVacio() throws IOException, GeneralSecurityException {
        KeyStore almacen = KeyStore.getInstance("PKCS12");
        almacen.load(null, null);
        return almacen;
    }

    private KeyPair generarPar() throws GeneralSecurityException {
        KeyPairGenerator generador = KeyPairGenerator.getInstance("EC");
        generador.initialize(new ECGenParameterSpec("secp256r1"), azar);
        return generador.generateKeyPair();
    }

    private BigInteger serie() {
        return new BigInteger(127, azar).add(BigInteger.ONE);
    }

    private static X500Name nombre(String comun) {
        return new X500NameBuilder(BCStyle.INSTANCE).addRDN(BCStyle.O, "Tiqueo").addRDN(BCStyle.CN, comun).build();
    }

    private static X509Certificate firmar(X509v3CertificateBuilder datos, PrivateKey clave)
            throws CertIOException, GeneralSecurityException {
        try {
            return new JcaX509CertificateConverter().getCertificate(
                datos.build(new JcaContentSignerBuilder(FIRMA).build(clave)));
        } catch (OperatorCreationException e) {
            throw new GeneralSecurityException("No se pudo firmar el certificado", e);
        }
    }
}
