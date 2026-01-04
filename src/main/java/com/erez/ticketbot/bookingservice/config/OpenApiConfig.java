package com.erez.ticketbot.bookingservice.config;


import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI inventoryServiceAPI() {
        Info in = new Info().title("Booking Service API").description("Booking Service API By Erez Cohen").version("v1.0.0");
        return new OpenAPI().info(in);

    }
}
