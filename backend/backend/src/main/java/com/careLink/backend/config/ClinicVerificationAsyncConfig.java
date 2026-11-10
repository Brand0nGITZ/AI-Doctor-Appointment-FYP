package com.careLink.backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/** Reads newly submitted clinic documents in the background, so submitting a registration returns straight away. */
@Configuration
public class ClinicVerificationAsyncConfig {
    @Bean
    ThreadPoolTaskExecutor clinicVerificationExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(2);
        executor.setThreadNamePrefix("clinic-verification-");
        return executor;
    }
}
