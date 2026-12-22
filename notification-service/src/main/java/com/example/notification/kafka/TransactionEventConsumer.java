package com.example.notification.kafka;

import com.example.notification.service.NotificationService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class TransactionEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(TransactionEventConsumer.class);

    private final ObjectMapper objectMapper;
    private final NotificationService notificationService;

    public TransactionEventConsumer(ObjectMapper objectMapper, NotificationService notificationService) {
        this.objectMapper = objectMapper;
        this.notificationService = notificationService;
    }

    // groupId tidak ditulis di sini, jadi diambil dari spring.kafka.consumer.group-id.
    // ConsumerRecord dipakai (bukan hanya String) supaya metadata Kafka-nya ikut terlihat:
    // key, partisi, dan offset.
    @KafkaListener(topics = "${app.kafka.topic.transaction-created}")
    public void onTransactionCreated(ConsumerRecord<String, String> record) {
        log.info("Event diterima: partition={}, offset={}, key={}",
                record.partition(), record.offset(), record.key());

        // Value hanya String; ObjectMapper yang memberi "arti" JSON pada String tersebut.
        JsonNode event = objectMapper.readTree(record.value());
        notificationService.sendNotification(event);
    }
}
