package com.testdataiq.backend.generation.api;

import com.testdataiq.backend.generation.CustomerDataGenerator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class DataGenerationConfiguration {

    @Bean
    CustomerDataGenerator customerDataGenerator() {
        return new CustomerDataGenerator();
    }
}
