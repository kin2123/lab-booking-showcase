package com.lab.reservation.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@Data
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private Jwt jwt = new Jwt();
    private Cors cors = new Cors();
    private Llm llm = new Llm();
    private Embedding embedding = new Embedding();
    private String uploadDir = "./uploads";
    private int maxUploadMb = 20;
    private int maxTextDocumentChars = 500_000;

    @Data
    public static class Jwt {
        private String secret;
        private int expireMinutes = 1440;
    }

    @Data
    public static class Cors {
        private List<String> origins = new ArrayList<>();
    }

    @Data
    public static class Llm {
        private String baseUrl = "https://open.bigmodel.cn/api/paas/v4";
        private String apiKey = "";
        private String model = "glm-4.7-flash";
        private List<String> fallbackModels = new ArrayList<>();
        private int timeoutSeconds = 120;
        private int requestTimeoutSeconds = 25;
    }

    @Data
    public static class Embedding {
        private String baseUrl = "https://api.siliconflow.cn/v1";
        private String apiKey = "";
        private String model = "BAAI/bge-m3";
        private int dimensions = 1024;
    }
}
