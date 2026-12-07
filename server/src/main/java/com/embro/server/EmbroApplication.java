package com.embro.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** Server for the DST inspector (spec: Tech). */
@SpringBootApplication
@ConfigurationPropertiesScan
public class EmbroApplication {

    public static void main(String[] args) {
        SpringApplication.run(EmbroApplication.class, args);
    }
}
