package com.example.notification.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final DecimalFormatSymbols ID_SYMBOLS = DecimalFormatSymbols.getInstance(Locale.of("id", "ID"));

    // Simulasi kirim notifikasi ke nasabah (cukup log).
    public void sendNotification(JsonNode event) {
        String accountId = event.get("accountId").asString();
        String transactionId = event.get("transactionId").asString();
        String type = event.get("type").asString();
        String status = event.get("status").asString();
        BigDecimal amount = event.get("amount").decimalValue();

        log.info("[NOTIF] {}: {} Rp{} {} ({})",
                accountId, typeLabel(type), formatRupiah(amount), statusLabel(status), transactionId);
    }

    private static String typeLabel(String type) {
        return switch (type) {
            case "TRANSFER" -> "Transfer";
            case "PAYMENT" -> "Pembayaran";
            case "TOPUP" -> "Top up";
            default -> type;
        };
    }

    private static String statusLabel(String status) {
        return "SUCCESS".equals(status) ? "berhasil" : "gagal";
    }

    // 150000.00 -> "150.000", 25000.50 -> "25.000,50"
    private static String formatRupiah(BigDecimal amount) {
        String pattern = amount.stripTrailingZeros().scale() <= 0 ? "#,##0" : "#,##0.00";
        return new DecimalFormat(pattern, ID_SYMBOLS).format(amount);
    }
}
