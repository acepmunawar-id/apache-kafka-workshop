# Fase 1: Producer dasar

## Tujuan
`POST /api/transactions` menerima transaksi, membuat event JSON, lalu mengirimnya ke topic `transaction.created` dengan key = `accountId`.

**Selesai jika:** pesan terlihat di Kafka UI, dan transaksi dengan `accountId` yang sama selalu masuk partisi yang sama.

## Konsep Kafka

### Topic
Topic adalah nama "saluran" tempat event disimpan, di sini `transaction.created`. Topic dibuat otomatis saat startup: Spring Boot membuat bean `KafkaAdmin`, lalu `KafkaAdmin` membuat topic dari setiap bean `NewTopic`. Kalau topic sudah ada, konfigurasinya tidak diubah.

### Partisi
Satu topic dibagi menjadi beberapa partisi (di sini 3). Partisi adalah unit paralelisme. Dalam satu consumer group, setiap partisi hanya dibaca oleh satu consumer. Jadi 3 partisi berarti maksimal 3 consumer yang bisa membaca secara paralel (Fase 6).

### Key
Key menentukan partisi: `hash(key) % jumlah partisi`. Karena key = `accountId`, semua event milik satu akun masuk ke partisi yang sama, sehingga **urutan event per akun terjaga**. Tanpa key, event satu akun bisa tersebar ke beberapa partisi dan urutannya tidak dijamin.

### Offset
Offset adalah nomor urut pesan **di dalam satu partisi**. Dimulai dari 0 dan selalu naik. Offset tidak berlaku untuk satu topic secara keseluruhan, jadi partisi yang berbeda bisa sama-sama punya offset 0. Pasangan (topic, partisi, offset) menunjuk tepat satu pesan.

### Serializer
Kafka hanya menyimpan bytes. Alurnya:

```
Map  --ObjectMapper-->  String JSON  --StringSerializer-->  bytes  -->  Kafka
```

Karena value sudah berupa String JSON, `StringSerializer` sudah cukup. Tidak perlu `JsonSerializer` atau class event.

## File yang dibuat atau diubah

| File | Perubahan |
|---|---|
| `transaction-service/pom.xml` | Menambah `spring-boot-starter-kafka` |
| `application.yml` | `bootstrap-servers`, serializer, nama topic, jumlah partisi, `use-big-decimal-for-floats` |
| `config/KafkaTopicConfig.java` | Bean `NewTopic` (3 partisi, replication factor 1) |
| `kafka/TransactionEventProducer.java` | Mengirim dengan `KafkaTemplate<String, String>`, lalu menulis log partisi dan offset |
| `service/TransactionService.java` | Validasi request, melengkapi event, mengubah Map menjadi String JSON |
| `controller/TransactionController.java` | Endpoint `POST /api/transactions`. Input tidak valid dibalas HTTP 400 |

### Konfigurasi (`application.yml`)

```yaml
spring:
  jackson:
    deserialization:
      use-big-decimal-for-floats: true   # 150000.00 dibaca sebagai BigDecimal, bukan double
  kafka:
    bootstrap-servers: ${KAFKA_BOOTSTRAP_SERVERS:localhost:9092}
    producer:
      key-serializer: org.apache.kafka.common.serialization.StringSerializer
      value-serializer: org.apache.kafka.common.serialization.StringSerializer

app:
  kafka:
    topic:
      transaction-created: transaction.created
      partitions: 3
      replication-factor: 1
```

### Alur di `TransactionService`
1. Validasi `accountId` (wajib), `type` (`TRANSFER`/`PAYMENT`/`TOPUP`), dan `status` (opsional, default `SUCCESS`).
2. `amount` diubah ke `BigDecimal` lewat `new BigDecimal(value.toString())`, jadi tidak pernah lewat `double`.
3. Tambahkan `eventId` (UUID), `transactionId`, `currency`, dan `createdAt`. Pakai `LinkedHashMap` supaya urutan field di JSON sama seperti kontrak.
4. `objectMapper.writeValueAsString(event)`, lalu kirim ke Kafka.

> `amount` negatif sengaja **tidak** ditolak. Di Fase 4 nilai ini dipakai untuk menyimulasikan poison message.

## Cara mengetes

```bash
curl -i -X POST http://localhost:8081/api/transactions \
  -H 'Content-Type: application/json' \
  -d '{"accountId":"ACC-001","type":"TRANSFER","amount":150000.00}'
```
```bash
curl -i -X POST http://localhost:8081/api/transactions \
  -H 'Content-Type: application/json' \
  -d '{"accountId":"ACC-001","type":"PAYMENT","amount":25000.50}'
```
```bash
curl -i -X POST http://localhost:8081/api/transactions \
  -H 'Content-Type: application/json' \
  -d '{"accountId":"ACC-002","type":"TOPUP","amount":100000}'
```

> Versi PowerShell dan cara import ke Postman ada di [curl.md](curl.md).

Contoh hasil pengujian:

| accountId | partition | offset |
|---|---|---|
| ACC-001 | 1 | 0 |
| ACC-001 | 1 | 1 |
| ACC-002 | 0 | 0 |

Semua transaksi `ACC-001` masuk partisi yang sama. `ACC-002` juga mendapat offset 0 karena partisinya berbeda.

Cara memeriksa:
- **Kafka UI:** http://localhost:8089 → Topics → `transaction.created` → Messages (kolom Key dan Partition).
- **CLI:**
  ```bash
  docker exec kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 \
    --topic transaction.created --from-beginning \
    --formatter-property print.key=true --formatter-property print.partition=true
  ```
