# Email Delivery Service

Supabase Auth memanggil `POST /api/v1/send-otp`. Aplikasi memverifikasi signature atas byte asli, mencatat ID event di PostgreSQL, lalu membaca satu profil aktif default. Jakarta Mail mengirim MIME HTML dan teks melalui TLS. Semua token berasal dari Supabase. Aplikasi menerima HTTP pada port 8080.

## Menjalankan dan menguji

Gunakan Java 21 dan Maven 3.9. Untuk pengujian penuh instal juga PostgreSQL native dengan utilitas server, Python 3, OpenSSL dan keytool. Jalankan sebagai pengguna biasa.

```sh
sh ops/smoke.sh
docker build -t smtp-service:local .
```

Skrip menjalankan `mvn clean verify` dengan cluster PostgreSQL sementara di loopback. Skrip menghentikan cluster saat selesai. SMTP tiruan hanya memakai loopback dan sertifikat berumur pendek. `mvn clean verify` sendiri menjalankan tes unit dan melewati integrasi yang membutuhkan cluster sementara.

Compose Linux memakai jaringan host agar PostgreSQL native dapat diakses di `127.0.0.1:5432`. Untuk menjalankan JAR langsung di workstation, set `SERVER_ADDRESS=127.0.0.1`.

Pada database baru, siapkan schema `delivery` yang dimiliki role aplikasi dan beri akses CONNECT ke database. Flyway menerapkan [skema V1](src/main/resources/db/migration/V1__delivery.sql). Server tujuan sudah memiliki schema dan migrasi ini. Gunakan secret manager untuk memuat variabel dari [.env.example](.env.example). File .env lama milik gateway menggunakan pengaturan lama.

```sh
java -jar target/delivery.jar profile
java -jar target/delivery.jar
curl -fsS http://127.0.0.1:8080/actuator/health
```

## Struktur

- `src/main/java/com/akmadnudin/gateway` berisi DeliveryApplication, MailApi, ProfileApi, Webhook, Letters, Profiles, Relay, CipherBox, Guard dan PublicSockets.
- `src/main/resources` berisi application.properties dan db/migration.
- `src/test/java` berisi DeliveryApplicationTest untuk kriptografi, templat, HTTP, PostgreSQL dan SMTP TLS.
- `ops` berisi health.sh, smoke.sh dan scan.sh untuk Trivy.
- Dockerfile dan docker-compose.yml mendefinisikan satu layanan Java.

## Operasi

1. Periksa [akses database dan Dokploy](docs/DOKPLOY_DEPLOYMENT.md) serta [keamanan](docs/SECURITY.md).
2. Buat [profil SMTP](docs/SMTP_PROVIDER_CONFIGURATION.md) melalui [Postman atau backend frontend](docs/API.md#post-apiv1smtp-profiles) atau CLI.
3. Siapkan [Cloudflare](docs/CLOUDFLARE_CONFIGURATION.md) dan [Send Email Hook](docs/SUPABASE_INTEGRATION.md) sesudah persetujuan.
4. Lihat [arsitektur](docs/ARCHITECTURE.md), [kontrak HTTP](docs/API.md) dan [diagnosis](docs/TROUBLESHOOTING.md).
