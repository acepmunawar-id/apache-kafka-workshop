package com.example.transaction.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfig {

    // KafkaAdmin (dibuat otomatis oleh Spring Boot) mencari semua bean NewTopic saat startup
    // dan membuat topic-nya di broker kalau belum ada. Topic yang sudah ada tidak diubah.
    @Bean
    public NewTopic transactionCreatedTopic(
            @Value("${app.kafka.topic.transaction-created}") String name,
            @Value("${app.kafka.topic.partitions}") int partitions,
            @Value("${app.kafka.topic.replication-factor}") short replicationFactor) {
        // 3 partisi = maksimal 3 consumer dalam satu group bisa membaca secara paralel (Fase 6).
        // Replication factor 1 karena broker kita hanya satu.
        return TopicBuilder.name(name)
                .partitions(partitions)
                .replicas(replicationFactor)
                .build();
    }
}
