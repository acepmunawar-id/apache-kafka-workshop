package com.example.transaction.kafka;

import org.apache.kafka.clients.producer.RecordMetadata;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletableFuture;

@Component
public class TransactionEventProducer {

    private static final Logger log = LoggerFactory.getLogger(TransactionEventProducer.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final String topic;

    public TransactionEventProducer(KafkaTemplate<String, String> kafkaTemplate,
                                    @Value("${app.kafka.topic.transaction-created}") String topic) {
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
    }

    public CompletableFuture<RecordMetadata> send(String accountId, String eventJson) {
        // Key = accountId. Partisi dipilih dari hash(key) % jumlah partisi, jadi semua event
        // milik akun yang sama selalu masuk partisi yang sama -> urutannya per akun terjaga.
        //
        // send() tidak menunggu broker: pesan masuk ke buffer producer, lalu dikirim oleh
        // thread I/O milik producer di background. Hasilnya datang lewat CompletableFuture.
        CompletableFuture<SendResult<String, String>> future;
        try {
            future = kafkaTemplate.send(topic, accountId, eventJson);
        } catch (KafkaException e) {
            // Pengecualian: kalau producer belum tahu metadata topic (mis. Kafka mati sejak awal),
            // send() menunggu sampai max.block.ms lalu langsung melempar exception.
            // Dijadikan future gagal supaya ditangani di tempat yang sama dengan kegagalan lain.
            future = CompletableFuture.failedFuture(e);
        }
        return future
                .thenApply(SendResult::getRecordMetadata)
                .whenComplete((metadata, ex) -> {
                    if (ex == null) {
                        // Offset = nomor urut pesan di dalam satu partisi.
                        log.info("Event terkirim: topic={}, key={}, partition={}, offset={}",
                                metadata.topic(), accountId, metadata.partition(), metadata.offset());
                    } else {
                        // Sampai di sini berarti producer sudah menyerah (retry habis atau timeout).
                        // Event TIDAK tersimpan di Kafka; tanpa penanganan lain, event ini hilang.
                        log.error("Event gagal dikirim: key={}, event={}", accountId, eventJson, ex);
                    }
                });
    }
}
