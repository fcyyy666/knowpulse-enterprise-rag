package com.knowpulse.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.redis.RedisVectorStore;
import org.springframework.ai.vectorstore.redis.RedisVectorStore.MetadataField;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;
import redis.clients.jedis.DefaultJedisClientConfig;
import redis.clients.jedis.HostAndPort;
import redis.clients.jedis.JedisPooled;

@Slf4j
@Configuration
public class VectorStoreConfig {

    @Bean(destroyMethod = "close")
    public JedisPooled jedisPooled(
            @Value("${spring.data.redis.host:localhost}") String host,
            @Value("${spring.data.redis.port:6380}") int port,
            @Value("${spring.data.redis.password:}") String password) {
        DefaultJedisClientConfig.Builder configBuilder = DefaultJedisClientConfig.builder()
                .timeoutMillis(10000);
        if (StringUtils.hasText(password)) {
            configBuilder.password(password);
        }
        return new JedisPooled(new HostAndPort(host, port), configBuilder.build());
    }

    @Bean
    public RedisVectorStore redisVectorStore(
            JedisPooled jedisPooled,
            EmbeddingModel embeddingModel,
            @Value("${knowpulse.rag.vector-index-name:knowpulse-idx}") String indexName,
            @Value("${knowpulse.rag.vector-prefix:kp:vec:}") String prefix) {
        log.info("Initializing RedisVectorStore index='{}', prefix='{}'", indexName, prefix);
        return RedisVectorStore.builder(jedisPooled, embeddingModel)
                .indexName(indexName)
                .prefix(prefix)
                .initializeSchema(true)
                .metadataFields(
                        MetadataField.tag("kbId"),
                        MetadataField.tag("docId"),
                        MetadataField.numeric("chunkId"),
                        MetadataField.numeric("chunkIndex"),
                        MetadataField.text("fileName")
                )
                .build();
    }
}
