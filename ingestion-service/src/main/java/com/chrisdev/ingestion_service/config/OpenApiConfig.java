package com.chrisdev.ingestion_service.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    private static License getLicense() {
        License license = new License();
        license.setName("Creative Commons Attribution-NonCommercial 4.0 International License");
        license.setUrl("https://creativecommons.org/licenses/by-nc/4.0/");
        return license;
    }

    private static Contact getContact() {
        Contact contact = new Contact();
        contact.setUrl("https://github.com/chr1stn23");
        contact.setEmail("lvchristian20@gmail.com");
        return contact;
    }

    @Bean
    public OpenAPI userServiceApiDocs() {
        return new OpenAPI()
                .info(new Info()
                        .title("Ingestion Service API")
                        .description("Ingestion Service API for Home Energy Tracker")
                        .version("1.0.0")
                        .contact(getContact())
                        .license(getLicense())
                );
    }
}
