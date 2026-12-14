package dev.craftport.config;

import java.nio.file.Path;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class DataRootConfig {
    @Bean
    Path dataRoot(CraftportProperties properties) {
        return properties.dataRoot();
    }
}
