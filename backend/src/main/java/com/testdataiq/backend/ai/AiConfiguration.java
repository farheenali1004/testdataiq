package com.testdataiq.backend.ai;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

@Configuration
class AiConfiguration {

    /** Settings are validated at startup by {@link AiConfigurationEnvironmentPostProcessor}. */
    @Bean
    AiSettings aiSettings(Environment environment) {
        return AiSettings.from(environment);
    }
}
