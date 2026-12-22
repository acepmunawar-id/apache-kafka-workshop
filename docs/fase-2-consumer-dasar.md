# Fase 2: Consumer dasar

## Tujuan
notification-service membaca event dari `transaction.created` dan menulis log notifikasi untuk setiap transaksi.

**Selesai jika:** setiap transaksi baru langsung memunculkan log notifikasi. Kalau notification-service dimatikan, lalu 5 transaksi dikirim, lalu service dinyalakan lagi, kelima transaksi tetap diproses.

## Konsep Kafka

### Consumer dan consumer group
`@KafkaListener` membaca topic sebagai anggota group `notification-service`. Kafka menyimpan offset terakhir yang sudah diproses **per group**. Karena itu, consumer yang mati lalu hidup lagi bisa lanjut dari posisi terakhirnya, dan pesan yang dikirim saat consumer mati tidak hilang.

### `auto.offset.reset`
Pengaturan ini **hanya berlaku saat group belum punya offset** yang tersimpan, misalnya saat group pertama kali jalan.

| Nilai | Perilaku |
|---|---|
| `earliest` | Baca dari pesan paling awal di partisi |
| `latest` (default) | Hanya baca pesan yang masuk setelah consumer jalan |

Kalau group sudah punya offset, pengaturan ini diabaikan dan consumer selalu lanjut dari offset terakhir yang di-commit.

### Deserializer
Kebalikan dari serializer:

```
Kafka  -->  bytes  --StringDeserializer-->  String  --ObjectMapper.readTree()-->  JsonNode
```

Kafka tidak tahu isi pesannya JSON. Format pesan murni kesepakatan antara producer dan consumer. Kalau producer mengubah format, consumer bisa gagal mem-parse (dibahas di Fase 4).

### Urutan pesan
Urutan hanya dijamin **di dalam satu partisi**. Pesan dari partisi 0 bisa diproses lebih dulu daripada pesan dari partisi 1, walaupun dikirim belakangan.

### Auto-commit
Di fase ini Spring otomatis meng-commit offset setelah listener selesai tanpa error. Di Fase 4 commit ini diatur sendiri.

## File yang dibuat atau diubah

| File | Perubahan |
|---|---|
| `notification-service/pom.xml` | Menambah `spring-boot-starter-kafka` |
| `application.yml` | `group-id`, `auto-offset-reset: earliest`, `StringDeserializer`, nama topic, `use-big-decimal-for-floats` |
| `kafka/TransactionEventConsumer.java` | `@KafkaListener` menerima `ConsumerRecord<String, String>`, menulis log partisi/offset/key, lalu mem-parse value ke `JsonNode` |
| `service/NotificationService.java` | Membaca field dari `JsonNode`, lalu menulis log `[NOTIF]` dengan format Rupiah |

### Konfigurasi (`application.yml`)

```yaml
spring:
  kafka:
    bootstrap-servers: ${KAFKA_BOOTSTRAP_SERVERS:localhost:9092}
    consumer:
      group-id: ${KAFKA_GROUP_ID:notification-service}
      auto-offset-reset: earliest
      key-deserializer: org.apache.kafka.common.serialization.StringDeserializer
      value-deserializer: org.apache.kafka.common.serialization.StringDeserializer
```

### Membaca `JsonNode` (Jackson 3)

```java
String accountId = event.get("accountId").asString();   // Jackson 2: asText()
BigDecimal amount = event.get("amount").decimalValue();
```

`use-big-decimal-for-floats: true` membuat `150000.00` dibaca sebagai `BigDecimal`, sehingga `decimalValue()` memberi nilai yang persis sama dengan yang dikirim producer.

### Format notifikasi

| type | Label |
|---|---|
| `TRANSFER` | Transfer |
| `PAYMENT` | Pembayaran |
| `TOPUP` | Top up |

`SUCCESS` ditulis "berhasil", `FAILED` ditulis "gagal". Nominal tanpa desimal ditulis `150.000`. Nominal dengan desimal ditulis `25.000,50`.

## Cara mengetes

### Tes 1: notifikasi langsung muncul

```bash
curl -i -X POST http://localhost:8081/api/transactions \
  -H 'Content-Type: application/json' \
  -d '{"accountId":"ACC-003","type":"PAYMENT","amount":75000}'
```

> Versi PowerShell dan cara import ke Postman ada di [curl.md](curl.md).

Contoh log notification-service:

```
Event diterima: partition=0, offset=0, key=ACC-002
[NOTIF] ACC-002: Top up Rp100.000 berhasil (TRX-20261222-0003)
Event diterima: partition=1, offset=0, key=ACC-001
[NOTIF] ACC-001: Transfer Rp150.000 berhasil (TRX-20261222-0001)
Event diterima: partition=1, offset=1, key=ACC-001
[NOTIF] ACC-001: Pembayaran Rp25.000,50 berhasil (TRX-20261222-0002)
```

### Tes 2: consumer mati, lalu hidup lagi
1. Matikan notification-service dengan Ctrl+C.
2. Kirim 5 transaksi:
   ```bash
   for i in 1 2 3 4 5; do
     curl -s -X POST http://localhost:8081/api/transactions \
       -H 'Content-Type: application/json' \
       -d "{\"accountId\":\"ACC-00$i\",\"type\":\"TOPUP\",\"amount\":${i}0000}"
     echo
   done
   ```
   Di Postman: klik **Send** 5 kali, atau pakai **Run collection** dengan *Iterations* = 5. Versi PowerShell ada di [curl.md](curl.md).
3. Buka Kafka UI → **Consumers** → `notification-service`. Kolom **lag** menunjukkan 5 pesan yang belum diproses.
4. Nyalakan lagi notification-service. Kelima notifikasi muncul, lalu lag kembali ke 0.
