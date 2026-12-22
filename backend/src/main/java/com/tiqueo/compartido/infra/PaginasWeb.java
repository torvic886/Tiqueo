package com.tiqueo.compartido.infra;

import java.io.IOException;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

/**
 * Sirve las pantallas de Angular (D-30: sin Nginx en el negocio). Una dirección como {@code /rifas/5}, que solo
 * conoce Angular, devuelve {@code index.html}.
 */
@Configuration(proxyBeanMethods = false)
class PaginasWeb implements WebMvcConfigurer {

    private static final String INICIO = "index.html";

    private final String carpeta;

    PaginasWeb(@Value("${tiqueo.web.paginas:classpath:/static/}") String carpeta) {
        this.carpeta = carpeta;
    }

    @Override
    public void addViewControllers(ViewControllerRegistry vistas) {
        vistas.addViewController("/").setViewName("forward:/" + INICIO);
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry recursos) {
        // Los archivos compilados llevan una huella en el nombre: si cambian, cambia su dirección.
        recursos.addResourceHandler("/*-*.js", "/*-*.css", "/media/**").addResourceLocations(carpeta, carpeta + "media/")
            .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePrivate().immutable());
        recursos.addResourceHandler("/**").addResourceLocations(carpeta).setCacheControl(CacheControl.noCache())
            .resourceChain(false).addResolver(new Angular());
    }

    private static class Angular extends PathResourceResolver {

        @Override
        protected Resource getResource(String ruta, Resource carpeta) throws IOException {
            Resource archivo = super.getResource(ruta, carpeta);
            boolean pantalla = !ruta.startsWith("api/") && !ruta.equals("api") && !ruta.contains(".");
            return archivo == null && pantalla ? super.getResource(INICIO, carpeta) : archivo;
        }
    }
}
