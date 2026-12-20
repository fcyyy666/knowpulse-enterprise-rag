package com.knowpulse;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.ai.vectorstore.redis.autoconfigure.RedisVectorStoreAutoConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(exclude = {RedisVectorStoreAutoConfiguration.class})
@MapperScan("com.knowpulse.mapper")
public class KnowPulseApplication {

    public static void main(String[] args) {
        // 缩短 JDK HttpClient 空闲长连接保活时间（默认 1200s），避免复用已被对端网关关闭的陈旧连接导致 Connection reset
        if (System.getProperty("jdk.httpclient.keepalive.timeout") == null) {
            System.setProperty("jdk.httpclient.keepalive.timeout", "25");
        }
        SpringApplication.run(KnowPulseApplication.class, args);
    }
}
