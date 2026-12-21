package com.lab.reservation.config;

import jakarta.annotation.PostConstruct;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("prod")
public class ProdConfigValidator {

    private static final String[] REQUIRED_ENV = {
            "MYSQL_PASSWORD", "JWT_SECRET", "CORS_ORIGINS", "LLM_API_KEY", "EMBEDDING_API_KEY"
    };

    @PostConstruct
    void validate() {
        for (String name : REQUIRED_ENV) {
            String value = System.getenv(name);
            if (value == null || value.isBlank()) {
                throw new IllegalStateException("生产环境缺少必需环境变量: " + name);
            }
        }
        String secret = System.getenv("JWT_SECRET");
        if (secret.length() < 32 || secret.contains("please-change") || secret.contains("change-me")) {
            throw new IllegalStateException("生产环境 JWT_SECRET 必须是至少 32 位的随机字符串");
        }
        if (System.getenv("CORS_ORIGINS").contains("*")) {
            throw new IllegalStateException("生产环境 CORS_ORIGINS 不能使用 *");
        }
    }
}
