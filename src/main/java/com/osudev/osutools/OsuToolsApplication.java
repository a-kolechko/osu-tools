package com.osudev.osutools;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class OsuToolsApplication {

    public static void main(String[] args) {
        SpringApplication.run(OsuToolsApplication.class, args);
    }
}
