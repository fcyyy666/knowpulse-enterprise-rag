package com.knowpulse.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.web.reactive.function.client.WebClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.JdkClientHttpConnector;

import java.net.http.HttpClient;
import java.time.Duration;

/**
 * 定制 Spring AI 调用大模型所用的 WebClient 连接器：
 * 使用 HTTP/1.1 与合理的连接/读取超时，避免 HTTP/2 空闲长连接被对端网关断开时触发 Connection reset。
 */
@Slf4j
@Configuration
public class AiWebClientConfig {

    @Bean
    public WebClientCustomizer aiWebClientCustomizer() {
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(15))
                .build();
        JdkClientHttpConnector connector = new JdkClientHttpConnector(httpClient);
        connector.setReadTimeout(Duration.ofSeconds(90));
        log.info("Configured WebClientCustomizer with JDK HTTP/1.1 connector (connectTimeout=15s, readTimeout=90s)");
        return builder -> builder.clientConnector(connector);
    }
}
