package com.reeldesk;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ReelDeskApplication {
    public static void main(String[] args) {
        SpringApplication.run(ReelDeskApplication.class, args);
    }
}
