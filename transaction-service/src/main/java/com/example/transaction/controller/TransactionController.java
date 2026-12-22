package com.example.transaction.controller;

import com.example.transaction.service.TransactionService;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

@RestController
@RequestMapping("/api/transactions")
public class TransactionController {

    private final TransactionService transactionService;

    public TransactionController(TransactionService transactionService) {
        this.transactionService = transactionService;
    }

    // Mengembalikan CompletableFuture: Spring MVC melepas thread HTTP dan baru menulis
    // response saat broker membalas (sukses) atau producer menyerah (gagal).
    @PostMapping
    public CompletableFuture<ResponseEntity<Map<String, Object>>> create(@RequestBody Map<String, Object> request) {
        return transactionService.createTransaction(request)
                .thenApply(body -> ResponseEntity.status(HttpStatus.CREATED).body(body))
                .exceptionally(ex -> {
                    // Kafka mati atau tidak terjangkau: transaksi belum tercatat, jadi client
                    // diberi tahu dengan jelas (503) supaya bisa mencoba lagi.
                    Map<String, Object> body = new LinkedHashMap<>();
                    body.put("error", "Kafka tidak tersedia, transaksi belum terkirim. Silakan coba lagi.");
                    body.put("detail", NestedExceptionUtils.getMostSpecificCause(ex).getMessage());
                    return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
                });
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleBadRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }
}
