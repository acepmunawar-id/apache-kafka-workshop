# Fase 3: Producer yang andal

## Tujuan
- Mengatur `acks=all` dan `enable.idempotence=true`.
- Menangani hasil kirim secara asynchronous (`CompletableFuture`), dengan log untuk sukses dan gagal.
- API tetap mengembalikan response yang jelas walaupun Kafka sedang mati.

**Selesai jika:** perilaku saat Kafka mati sudah dipahami dan ditangani.

## Konsep Kafka

### `acks`
Menentukan kapan broker menganggap pesan "sudah diterima":

| Nilai | Producer menunggu | Risiko |
|---|---|---|
| `0` | Tidak menunggu sama sekali | Paling cepat, paling mudah hilang |
| `1` | Pesan ditulis di leader | Hilang kalau leader mati sebelum replikasi |
| `all` (`-1`) | Pesan ditulis di semua replica yang in-sync | Paling aman |

Di project ini broker hanya satu, jadi efeknya belum terasa. Di cluster sungguhan, `acks=all` mencegah pesan hilang saat leader mati.

### Retries dan `delivery.timeout.ms`
Producer otomatis mengulang kirim saat terjadi gangguan sementara, misalnya broker sedang restart. Yang membatasi bukan jumlah retry, tetapi **total waktu** sejak `send()` dipanggil (`delivery.timeout.ms`, di sini 15 detik). Kalau Kafka hidup lagi dalam waktu itu, pesan tetap terkirim.

### Kenapa pesan bisa dobel
Broker sudah menulis pesan, tetapi balasannya hilang di jaringan. Producer mengira pengiriman gagal, lalu mengirim ulang. Akibatnya pesan tersimpan dua kali.

### Idempotent producer
Setiap pesan diberi `producerId` dan nomor urut (sequence number). Kalau broker menerima nomor urut yang sama dua kali, duplikatnya dibuang. Sejak Kafka 3.0, `acks=all` dan idempotence sudah menjadi default. Di sini keduanya ditulis eksplisit supaya terlihat.

> Idempotent producer hanya mencegah duplikat akibat **retry producer**. Duplikat di sisi consumer ditangani terpisah di Fase 5.

### Kenapa pesan bisa hilang
Kalau producer akhirnya menyerah (retry habis atau timeout), event **tidak tersimpan di mana pun**. Di project ini, client diberi tahu lewat HTTP 503 supaya mencoba lagi. Di production biasanya dipakai pola seperti *transactional outbox* (event disimpan dulu ke database, lalu dikirim ke Kafka).

### `max.block.ms`
Batas waktu `send()` menunggu metadata broker. Kalau Kafka mati sejak awal, `send()` tertahan selama ini. Default-nya 60 detik, terlalu lama untuk request HTTP, jadi diubah menjadi 5 detik.

## File yang diubah

| File | Perubahan |
|---|---|
| `application.yml` | `acks: all`, `retries`, `enable.idempotence`, `max.block.ms`, `request.timeout.ms`, `delivery.timeout.ms` |
| `kafka/TransactionEventProducer.java` | Mengembalikan `CompletableFuture<RecordMetadata>`. Log sukses atau gagal di `whenComplete` |
| `service/TransactionService.java` | `createTransaction` mengembalikan `CompletableFuture<Map<String, Object>>` |
| `controller/TransactionController.java` | Mengembalikan `CompletableFuture<ResponseEntity>`. Sukses dibalas 201, Kafka gagal dibalas 503, input salah tetap 400 |

### Konfigurasi producer

```yaml
spring:
  kafka:
    producer:
      acks: all
      retries: 2147483647
      properties:
        enable.idempotence: true
        max.block.ms: 5000           # tunggu metadata broker maksimal 5 detik
        request.timeout.ms: 10000    # batas satu request ke broker
        delivery.timeout.ms: 15000   # batas total termasuk semua retry
```

Aturan Kafka: `delivery.timeout.ms` harus >= `linger.ms` + `request.timeout.ms`. Kalau tidak, producer gagal dibuat.

### Dua jenis kegagalan saat Kafka mati

| Kondisi | Yang terjadi di `send()` | Waktu sampai gagal |
|---|---|---|
| Producer **belum** pernah tahu metadata topic (Kafka mati sejak service start) | `send()` tertahan, lalu **langsung melempar** `KafkaException` | `max.block.ms` (5 detik) |
| Metadata sudah ada (Kafka mati setelah sempat jalan) | Pesan masuk buffer dan di-retry, lalu future selesai dengan error | `delivery.timeout.ms` (15 detik) |

Supaya keduanya ditangani di satu tempat, exception sinkron diubah menjadi future yang gagal:

```java
CompletableFuture<SendResult<String, String>> future;
try {
    future = kafkaTemplate.send(topic, accountId, eventJson);
} catch (KafkaException e) {
    future = CompletableFuture.failedFuture(e);
}
```

> **Catatan dari pengujian:** versi pertama tanpa `try/catch` ini menghasilkan HTTP 500 saat Kafka tidak terjangkau, karena exception sinkron tidak tertangkap oleh `exceptionally()`.

### Response API

| Kondisi | HTTP | Body |
|---|---|---|
| Sukses | 201 | Event + `partition` + `offset` |
| Input tidak valid | 400 | `{"error": "type harus salah satu dari [...]"}` |
| Kafka tidak tersedia | 503 | `{"error": "Kafka tidak tersedia, transaksi belum terkirim. Silakan coba lagi.", "detail": "..."}` |

Controller mengembalikan `CompletableFuture`, sehingga Spring MVC melepas thread HTTP selama menunggu broker. Response baru ditulis saat future selesai.

## Cara mengetes

### Tes 1: Kafka hidup

```bash
curl -i -X POST http://localhost:8081/api/transactions \
  -H 'Content-Type: application/json' \
  -d '{"accountId":"ACC-001","type":"TRANSFER","amount":150000}'
```

> Versi PowerShell dan cara import ke Postman ada di [curl.md](curl.md).

Hasil: **201**, dan notifikasi muncul di notification-service.

### Tes 2: Kafka mati

```bash
docker compose stop kafka
```

Kirim `curl` yang sama. Setelah sekitar 15 detik, response menjadi **503** dan log menampilkan `Event gagal dikirim`.

> Di Postman, pastikan **Settings → General → Request timeout** lebih dari 15 detik (atau 0 = tanpa batas), supaya Postman tidak menyerah sebelum menerima 503.

### Tes 3: Kafka hidup lagi saat retry masih berjalan
1. Kirim `curl`.
2. Dalam waktu kurang dari 15 detik, jalankan `docker compose start kafka`.
3. Hasilnya tetap **201**. Pesan tersampaikan berkat retry, dan tidak dobel berkat idempotence.

### Hasil pengujian

| Skenario | Hasil |
|---|---|
| Kafka hidup | HTTP 201 dalam ±0,5 detik. Log konfigurasi: `acks = -1`, `enable.idempotence = true` |
| Kafka tidak terjangkau sejak start (`bootstrap-servers=localhost:9999`) | HTTP 503 dalam ±5,5 detik (`max.block.ms`) |

Selesai tes, pastikan Kafka hidup lagi: `docker compose start kafka`.
