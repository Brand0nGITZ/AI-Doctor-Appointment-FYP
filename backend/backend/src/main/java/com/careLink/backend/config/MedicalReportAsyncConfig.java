package com.careLink.backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/** Keeps slow OCR work away from the single scheduling thread used by appointment reminders. */
@Configuration
public class MedicalReportAsyncConfig {
    @Bean
    ThreadPoolTaskExecutor medicalReportExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setThreadNamePrefix("medical-report-");
        return executor;
    }
}
