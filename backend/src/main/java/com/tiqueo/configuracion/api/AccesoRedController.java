package com.tiqueo.configuracion.api;

import java.security.cert.CertificateEncodingException;
import java.security.cert.X509Certificate;
import java.util.Optional;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.tiqueo.configuracion.AccesoRedService;
import com.tiqueo.configuracion.AccesoRedService.Estado;
import com.tiqueo.configuracion.infra.RedLocal.Firewall;

import jakarta.servlet.http.HttpServletRequest;

/** Acceso desde otros dispositivos: solo ADM, salvo el certificado, que el celular descarga antes de entrar. */
@RestController
@RequestMapping("/api/acceso")
class AccesoRedController {

    private static final MediaType CERTIFICADO = MediaType.parseMediaType("application/x-x509-ca-cert");

    private final AccesoRedService acceso;

    AccesoRedController(AccesoRedService acceso) {
        this.acceso = acceso;
    }

    record Cambio(boolean activo) {
    }

    @GetMapping
    @PreAuthorize("hasRole('ADM')")
    Estado estado() {
        return acceso.estado();
    }

    /** Aparte porque Windows tarda uno o dos segundos en responder. */
    @GetMapping("/firewall")
    @PreAuthorize("hasRole('ADM')")
    Firewall firewall() {
        return acceso.firewall();
    }

    @PutMapping
    @PreAuthorize("hasRole('ADM')")
    Estado cambiar(@RequestBody Cambio cambio, HttpServletRequest peticion) {
        return acceso.cambiar(cambio.activo(), peticion.isSecure());
    }

    @GetMapping("/tiqueo.crt")
    ResponseEntity<byte[]> certificado() throws CertificateEncodingException {
        Optional<X509Certificate> certificado = acceso.certificado();
        if (certificado.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok().contentType(CERTIFICADO).cacheControl(CacheControl.noStore())
            .body(certificado.get().getEncoded());
    }
}
