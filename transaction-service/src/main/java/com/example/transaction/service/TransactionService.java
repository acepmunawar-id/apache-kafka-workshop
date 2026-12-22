package com.example.transaction.service;

import com.example.transaction.kafka.TransactionEventProducer;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class TransactionService {

    private static final Set<String> TYPES = Set.of("TRANSFER", "PAYMENT", "TOPUP");
    private static final Set<String> STATUSES = Set.of("SUCCESS", "FAILED");
    private static final DateTimeFormatter TRX_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

    // Nomor urut transactionId. Hanya di memori, jadi kembali ke 1 kalau service di-restart.
    private final AtomicInteger sequence = new AtomicInteger();

    private final TransactionEventProducer producer;
    private final ObjectMapper objectMapper;

    public TransactionService(TransactionEventProducer producer, ObjectMapper objectMapper) {
        this.producer = producer;
        this.objectMapper = objectMapper;
    }

    public CompletableFuture<Map<String, Object>> createTransaction(Map<String, Object> request) {
        String accountId = requireText(request, "accountId");
        String type = requireText(request, "type").toUpperCase();
        if (!TYPES.contains(type)) {
            throw new IllegalArgumentException("type harus salah satu dari " + TYPES);
        }
        String status = String.valueOf(request.getOrDefault("status", "SUCCESS")).toUpperCase();
        if (!STATUSES.contains(status)) {
            throw new IllegalArgumentException("status harus salah satu dari " + STATUSES);
        }
        // Amount negatif sengaja tidak ditolak di sini: di Fase 4 dipakai untuk
        // mensimulasikan pesan yang membuat consumer gagal (poison message).
        BigDecimal amount = toBigDecimal(request.get("amount"));

        // LinkedHashMap supaya urutan field di JSON sama seperti kontrak event.
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("eventId", UUID.randomUUID().toString());
        event.put("transactionId", nextTransactionId());
        event.put("accountId", accountId);
        event.put("type", type);
        event.put("amount", amount);
        event.put("currency", "IDR");
        event.put("status", status);
        event.put("createdAt", Instant.now().truncatedTo(ChronoUnit.SECONDS).toString());

        // Tidak ada class event: Map diubah menjadi String JSON, lalu String itu yang dikirim ke Kafka.
        String eventJson = objectMapper.writeValueAsString(event);
        return producer.send(accountId, eventJson).thenApply(metadata -> {
            Map<String, Object> response = new LinkedHashMap<>(event);
            response.put("partition", metadata.partition());
            response.put("offset", metadata.offset());
            return response;
        });
    }

    private String nextTransactionId() {
        String date = LocalDate.now(ZoneOffset.UTC).format(TRX_DATE);
        return "TRX-%s-%04d".formatted(date, sequence.incrementAndGet());
    }

    private static String requireText(Map<String, Object> request, String field) {
        Object value = request.get(field);
        if (value == null || value.toString().isBlank()) {
            throw new IllegalArgumentException(field + " wajib diisi");
        }
        return value.toString().trim();
    }

    private static BigDecimal toBigDecimal(Object value) {
        if (value == null) {
            throw new IllegalArgumentException("amount wajib diisi");
        }
        try {
            // toString() dulu supaya tidak lewat double (mis. 0.1 tetap 0.1).
            return new BigDecimal(value.toString());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("amount harus berupa angka");
        }
    }
}
