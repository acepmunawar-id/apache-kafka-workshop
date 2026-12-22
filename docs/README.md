# Dokumentasi: Transaction Notification Service

Project belajar dasar Apache Kafka dengan Java 21 dan Spring Boot 4.2.1.
Dua service berkomunikasi lewat Kafka:

- **transaction-service** (producer, port 8081): menerima transaksi lewat REST API, lalu mengirim event ke Kafka.
- **notification-service** (consumer, port 8082): membaca event transaksi dari Kafka, lalu "mengirim" notifikasi ke nasabah (disimulasikan dengan log).

## Arsitektur

```
Client (curl / Postman)
   │ POST /api/transactions
   ▼
transaction-service (port 8081)
   │ produce event (key = accountId, value = String JSON)
   ▼
Kafka topic: transaction.created (3 partisi)
   │ consume (group: notification-service)
   ▼
notification-service (port 8082)
   └── log [NOTIF] ...
```

## Progres per fase

| Fase | Topik | Status | Dokumen |
|---|---|---|---|
| - | **Kumpulan curl (Postman / terminal)** | - | [curl.md](curl.md) |
| 0 | Setup project | Selesai | [fase-0-setup.md](fase-0-setup.md) |
| 1 | Producer dasar | Selesai | [fase-1-producer-dasar.md](fase-1-producer-dasar.md) |
| 2 | Consumer dasar | Selesai | [fase-2-consumer-dasar.md](fase-2-consumer-dasar.md) |
| 3 | Producer yang andal | Selesai | [fase-3-producer-andal.md](fase-3-producer-andal.md) |
| 4 | Consumer yang andal + Dead Letter Topic | Belum | - |
| 5 | Idempotency dengan Redis | Belum | - |
| 6 | Scaling dan consumer lag | Belum | - |
| 7 | Dockerize | Belum | - |

## Infrastruktur

Berjalan lewat `docker-compose.yml` di root project (`docker compose up -d`).

| Service | Dari komputer (host) | Dari container lain |
|---|---|---|
| Kafka 4.4.0 (KRaft) | `localhost:9092` | `kafka:29092` |
| Kafka UI | http://localhost:8089 | - |
| Redis 8 | `localhost:6379` | `redis:6379` |
| Redis Insight | http://localhost:5540 | - |

## Tech stack

- Java 21, Spring Boot 4.2.1, Spring for Apache Kafka 4.2.1 (Kafka client 4.4.0), Maven multi-module.
- **Jackson 3**: package-nya `tools.jackson.databind.*`, bukan `com.fasterxml.jackson.databind.*` seperti di Jackson 2.
- **Tanpa DTO**: request dibaca sebagai `Map<String, Object>`, event dikirim sebagai String JSON, consumer mem-parse String ke `JsonNode`.
- Tanpa Lombok dan tanpa unit test. Pengetesan dilakukan manual lewat `curl`, log, dan Kafka UI.

## Kontrak event

Topic `transaction.created`, key = `accountId` (String), value = String JSON:

```json
{
  "eventId": "6f1c2a7e-0b4d-4c1e-9a7a-2d3f5b8c9e01",
  "transactionId": "TRX-20261222-0001",
  "accountId": "ACC-001",
  "type": "TRANSFER",
  "amount": 150000.00,
  "currency": "IDR",
  "status": "SUCCESS",
  "createdAt": "2026-12-22T10:15:30Z"
}
```

| Field | Keterangan |
|---|---|
| `eventId` | UUID, unik per event. Dipakai untuk idempotency (Fase 5) |
| `transactionId` | `TRX-<yyyyMMdd>-<nomor urut>`. Nomor urut hanya di memori, kembali ke 0001 setelah restart |
| `type` | `TRANSFER`, `PAYMENT`, atau `TOPUP` |
| `amount` | Selalu diolah sebagai `BigDecimal`, tidak pernah `double` |
| `status` | `SUCCESS` (default) atau `FAILED` |

## Catatan lingkungan (Windows + WSL)

- JDK dan Maven terpasang di Windows (scoop). Jalankan `mvn` dari PowerShell atau terminal Windows.
- Service yang jalan di Windows **tidak bisa** dihubungi dengan `curl` dari WSL, karena jaringannya terpisah. Pakai Postman, Git Bash, atau PowerShell.
- Contoh curl di dokumentasi ditulis dalam format bash. Format ini bisa langsung di-import ke Postman dan dijalankan di Git Bash. Versi PowerShell ada di [curl.md](curl.md).

## Menjalankan

```bash
docker compose up -d                              # infrastruktur
mvn -pl transaction-service spring-boot:run       # terminal 1
mvn -pl notification-service spring-boot:run      # terminal 2
```
