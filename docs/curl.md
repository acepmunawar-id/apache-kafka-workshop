# Kumpulan curl

Semua request untuk mengetes project ini. Setiap request ditulis dalam dua format:

| Format | Dipakai di |
|---|---|
| **curl (bash)** | Postman (Import → Raw text), Git Bash, terminal Linux/macOS, terminal IntelliJ yang memakai Git Bash |
| **PowerShell** | Windows PowerShell 5.1 / 7 |

## Cara import ke Postman
1. Copy blok **curl (bash)**.
2. Di Postman klik **Import** (atau `Ctrl+O`), lalu paste ke kolom *Paste cURL, Raw text or URL*.
3. Request otomatis terbuka dengan method, URL, header, dan body JSON yang sudah terisi. Klik **Send**.

Kalau mau mengetik manual di Postman:
- Method `POST`, URL `http://localhost:8081/api/transactions`.
- Tab **Body** → **raw** → **JSON**, lalu paste JSON dari blok curl (bagian setelah `-d`).

## Catatan PowerShell
- Pakai `curl.exe`, bukan `curl`. Di PowerShell, `curl` adalah alias untuk `Invoke-WebRequest`.
- PowerShell tidak mengenal `\` sebagai penyambung baris, jadi perintahnya ditulis dalam satu baris.
- Tanda kutip ganda di dalam JSON di-escape menjadi `\"`.
- Service yang jalan di Windows tidak bisa dihubungi dari terminal WSL. Pakai PowerShell, Git Bash, atau Postman.

---

## Fase 0: cek service hidup

Response **404** dari Spring berarti service sudah jalan. *Connection refused* berarti service belum jalan.

**curl (bash)**
```bash
curl -i http://localhost:8081/
```
```bash
curl -i http://localhost:8082/
```

**PowerShell**
```powershell
curl.exe -i http://localhost:8081/
curl.exe -i http://localhost:8082/
```

---

## Membuat transaksi (Fase 1 dan seterusnya)

Endpoint: `POST http://localhost:8081/api/transactions`

| Field body | Wajib | Nilai |
|---|---|---|
| `accountId` | Ya | Teks, mis. `ACC-001` |
| `type` | Ya | `TRANSFER`, `PAYMENT`, `TOPUP` |
| `amount` | Ya | Angka, mis. `150000.00` |
| `status` | Tidak | `SUCCESS` (default) atau `FAILED` |

### 1. Transfer ACC-001

**curl (bash)**
```bash
curl -i -X POST http://localhost:8081/api/transactions \
  -H 'Content-Type: application/json' \
  -d '{"accountId":"ACC-001","type":"TRANSFER","amount":150000.00}'
```

**PowerShell**
```powershell
curl.exe -i -X POST http://localhost:8081/api/transactions -H "Content-Type: application/json" -d '{\"accountId\":\"ACC-001\",\"type\":\"TRANSFER\",\"amount\":150000.00}'
```

### 2. Pembayaran ACC-001 (nominal dengan desimal)

**curl (bash)**
```bash
curl -i -X POST http://localhost:8081/api/transactions \
  -H 'Content-Type: application/json' \
  -d '{"accountId":"ACC-001","type":"PAYMENT","amount":25000.50}'
```

**PowerShell**
```powershell
curl.exe -i -X POST http://localhost:8081/api/transactions -H "Content-Type: application/json" -d '{\"accountId\":\"ACC-001\",\"type\":\"PAYMENT\",\"amount\":25000.50}'
```

### 3. Top up ACC-002

**curl (bash)**
```bash
curl -i -X POST http://localhost:8081/api/transactions \
  -H 'Content-Type: application/json' \
  -d '{"accountId":"ACC-002","type":"TOPUP","amount":100000}'
```

**PowerShell**
```powershell
curl.exe -i -X POST http://localhost:8081/api/transactions -H "Content-Type: application/json" -d '{\"accountId\":\"ACC-002\",\"type\":\"TOPUP\",\"amount\":100000}'
```

### 4. Pembayaran ACC-003

**curl (bash)**
```bash
curl -i -X POST http://localhost:8081/api/transactions \
  -H 'Content-Type: application/json' \
  -d '{"accountId":"ACC-003","type":"PAYMENT","amount":75000}'
```

**PowerShell**
```powershell
curl.exe -i -X POST http://localhost:8081/api/transactions -H "Content-Type: application/json" -d '{\"accountId\":\"ACC-003\",\"type\":\"PAYMENT\",\"amount\":75000}'
```

### 5. Transaksi dengan status FAILED

**curl (bash)**
```bash
curl -i -X POST http://localhost:8081/api/transactions \
  -H 'Content-Type: application/json' \
  -d '{"accountId":"ACC-001","type":"TRANSFER","amount":500000,"status":"FAILED"}'
```

**PowerShell**
```powershell
curl.exe -i -X POST http://localhost:8081/api/transactions -H "Content-Type: application/json" -d '{\"accountId\":\"ACC-001\",\"type\":\"TRANSFER\",\"amount\":500000,\"status\":\"FAILED\"}'
```

Response sukses (**201 Created**):
```json
{
  "eventId": "b4d78096-a4db-4deb-bbf0-c66b404f5608",
  "transactionId": "TRX-20261222-0001",
  "accountId": "ACC-001",
  "type": "TRANSFER",
  "amount": 150000.00,
  "currency": "IDR",
  "status": "SUCCESS",
  "createdAt": "2026-12-22T10:45:46Z",
  "partition": 1,
  "offset": 0
}
```

---

## Validasi input (harus 400 Bad Request)

### type tidak valid

**curl (bash)**
```bash
curl -i -X POST http://localhost:8081/api/transactions \
  -H 'Content-Type: application/json' \
  -d '{"accountId":"ACC-001","type":"WITHDRAW","amount":10000}'
```

**PowerShell**
```powershell
curl.exe -i -X POST http://localhost:8081/api/transactions -H "Content-Type: application/json" -d '{\"accountId\":\"ACC-001\",\"type\":\"WITHDRAW\",\"amount\":10000}'
```

Response: `{"error":"type harus salah satu dari [TRANSFER, PAYMENT, TOPUP]"}`. Urutan isi daftarnya bisa berbeda.

### accountId kosong

**curl (bash)**
```bash
curl -i -X POST http://localhost:8081/api/transactions \
  -H 'Content-Type: application/json' \
  -d '{"type":"TRANSFER","amount":10000}'
```

**PowerShell**
```powershell
curl.exe -i -X POST http://localhost:8081/api/transactions -H "Content-Type: application/json" -d '{\"type\":\"TRANSFER\",\"amount\":10000}'
```

Response: `{"error":"accountId wajib diisi"}`

### amount bukan angka

**curl (bash)**
```bash
curl -i -X POST http://localhost:8081/api/transactions \
  -H 'Content-Type: application/json' \
  -d '{"accountId":"ACC-001","type":"TRANSFER","amount":"seratus ribu"}'
```

**PowerShell**
```powershell
curl.exe -i -X POST http://localhost:8081/api/transactions -H "Content-Type: application/json" -d '{\"accountId\":\"ACC-001\",\"type\":\"TRANSFER\",\"amount\":\"seratus ribu\"}'
```

Response: `{"error":"amount harus berupa angka"}`

---

## Fase 2: kirim 5 transaksi sekaligus (tes consumer mati lalu hidup)

**curl (bash)**
```bash
for i in 1 2 3 4 5; do
  curl -s -X POST http://localhost:8081/api/transactions \
    -H 'Content-Type: application/json' \
    -d "{\"accountId\":\"ACC-00$i\",\"type\":\"TOPUP\",\"amount\":${i}0000}"
  echo
done
```

**PowerShell**
```powershell
1..5 | ForEach-Object { curl.exe -s -X POST http://localhost:8081/api/transactions -H "Content-Type: application/json" -d "{\`"accountId\`":\`"ACC-00$_\`",\`"type\`":\`"TOPUP\`",\`"amount\`":$($_ * 10000)}"; "" }
```

**Postman:** perulangan tidak bisa di-import. Ada dua pilihan:
- Klik **Send** 5 kali pada request "Transfer ACC-001".
- Simpan request ke sebuah Collection, lalu jalankan dengan **Run collection** dan isi *Iterations* = 5.

---

## Fase 3: tes saat Kafka mati

1. Matikan Kafka:
   ```bash
   docker compose stop kafka
   ```
2. Kirim request "Transfer ACC-001" di atas. Setelah sekitar 15 detik, response menjadi **503 Service Unavailable**:
   ```json
   {
     "error": "Kafka tidak tersedia, transaksi belum terkirim. Silakan coba lagi.",
     "detail": "Expiring 1 record(s) for transaction.created-1: 15006 ms has passed since batch creation"
   }
   ```
   Isi `detail` bisa berbeda, tergantung kondisinya.
3. Nyalakan lagi Kafka:
   ```bash
   docker compose start kafka
   ```

> Di Postman, naikkan batas waktu request di **Settings → General → Request timeout** (atau biarkan 0 = tanpa batas), supaya Postman tidak menyerah lebih dulu sebelum menerima 503.
