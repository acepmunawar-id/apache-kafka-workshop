# Fase 0: Setup project

## Tujuan
Membuat struktur Maven multi-module (parent + 2 module service) yang bisa dijalankan tanpa error.

**Selesai jika:** kedua service jalan di port 8081 dan 8082.

## Konsep Kafka
Belum ada. Fase ini hanya menyiapkan kerangka project. Dependency Kafka baru ditambahkan di Fase 1.

## Struktur project

```
apache-kafka-workshop/
├── docker-compose.yml
├── pom.xml                          (parent, packaging pom)
├── transaction-service/
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/example/transaction/
│       │   ├── TransactionServiceApplication.java
│       │   ├── controller/   service/   kafka/   config/
│       └── resources/application.yml
└── notification-service/
    ├── pom.xml
    └── src/main/
        ├── java/com/example/notification/
        │   ├── NotificationServiceApplication.java
        │   ├── kafka/   service/   config/
        └── resources/application.yml
```

## File yang dibuat

| File | Isi |
|---|---|
| `pom.xml` | Parent `spring-boot-starter-parent` 4.2.1, `java.version` 21, daftar 2 module |
| `transaction-service/pom.xml` | `spring-boot-starter-webmvc` + `spring-boot-maven-plugin` |
| `notification-service/pom.xml` | Sama seperti di atas |
| `*Application.java` | Main class `@SpringBootApplication` |
| `transaction-service/.../application.yml` | `server.port: 8081` |
| `notification-service/.../application.yml` | `server.port: ${SERVER_PORT:8082}`. Port bisa diganti lewat env, dipakai untuk 2 instance di Fase 6 |
| `.gitignore` | `target/` dan file IDE |

> Di Spring Boot 4, starter web bernama `spring-boot-starter-webmvc`. Nama lama `spring-boot-starter-web` sudah deprecated.

## Cara menjalankan dan mengetes

```bash
mvn -pl transaction-service spring-boot:run      # terminal 1
mvn -pl notification-service spring-boot:run     # terminal 2
```

Response 404 dari Spring berarti service sudah hidup.

```bash
curl -i http://localhost:8081/
```
```bash
curl -i http://localhost:8082/
```

> Versi PowerShell dan cara import ke Postman ada di [curl.md](curl.md).

Log harus menampilkan `Tomcat started on port 8081` dan `Tomcat started on port 8082`.
