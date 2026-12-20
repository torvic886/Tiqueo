package com.tiqueo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** Arranque de Tiqueo (monolito modular, ver 04_ARQUITECTURA §3). */
@SpringBootApplication
@ConfigurationPropertiesScan
public class TiqueoApplication {

    public static void main(String[] args) {
        SpringApplication.run(TiqueoApplication.class, args);
    }
}
