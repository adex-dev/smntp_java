# Alur pengiriman

Traefik meneruskan POST ke MailApi. Webhook memverifikasi header dan raw body. Letters membaca user dan email_data dari JSON bertanda tangan. Aplikasi menolak aksi yang tidak dikenal sebelum membuka koneksi SMTP.

Satu transaksi PostgreSQL memakai advisory lock untuk memeriksa ID, menghitung batas 60 per menit lintas replika dan menulis klaim. Lock lepas sebelum koneksi SMTP. Tabel hook_receipt hanya memuat event_id, state dan created_at. Klaim berumur lebih dari 24 jam dihapus saat request valid berikutnya. Timestamp berlaku ±300 detik.

Setiap pengiriman membaca ulang smtp_profile. Relay memakai Jakarta Mail Session baru, memeriksa sertifikat dan nama host, lalu mengirim multipart/alternative. Penerimaan terakhir oleh SMTP menghasilkan sent. Putus koneksi atau kegagalan menghasilkan failed. Jika proses mati, claimed tetap memblokir duplikat. Dalam perubahan email ganda, kegagalan setelah email pertama dapat berarti hanya satu penerima berhasil. Minta tindakan autentikasi baru untuk pemulihan.

## PostgreSQL

Database smtp_service menggunakan schema delivery. Flyway mengelola flyway_schema_history. Kolom smtp_profile mengikuti tipe berikut.

| Kolom | Tipe |
|---|---|
| id | UUID PRIMARY KEY |
| name | VARCHAR(100) UNIQUE |
| host, username, sender_email, reply_to | VARCHAR(255) |
| port | INTEGER 1–65535 |
| password_encrypted | TEXT |
| auth_enabled, is_active, is_default | BOOLEAN |
| encryption_type | VARCHAR(20), STARTTLS atau SSL_TLS |
| sender_name | VARCHAR(150) |
| created_at, updated_at | TIMESTAMPTZ |

Indeks unik parsial membatasi satu default aktif. Status default mewajibkan is_active. CLI dan API profil memakai transaksi yang sama untuk mengganti default. Gunakan CLI untuk memperbarui kolom yang terikat ke enkripsi.

## Inventaris refactoring

Repo awal belum memiliki commit. Daftar ini membandingkan pohon kerja sebelum dan sesudah audit.

- Berkas Java baru meliputi DeliveryApplication.java, Letters.java, Profiles.java, PublicSockets.java, Webhook.java.
- Berkas Java yang direvisi meliputi CipherBox.java, Guard.java, MailApi.java, Relay.java.
- Berkas Java yang dihapus meliputi Accounts.java, Dashboard.java, DeliveryWorker.java, Gateway.java, MailPolicy.java, MailQueue.java, Options.java, Providers.java, Submission.java, WebSecurity.java.
- V1__delivery.sql menggantikan V1__gateway.sql untuk database khusus yang baru. Migrasi lama hanya sesuai dengan database gateway terdahulu.
- Dashboard beserta template HTML, stylesheet, bootstrap PostgreSQL, Dockerfile database dan GatewayTest lama dihapus. DeliveryApplicationTest memakai PostgreSQL native sementara dan SMTP TLS tiruan.
- README, delapan dokumen operasional, pom.xml, application.properties, .env.example, Compose, Dockerfile, health.sh, scan.sh dan smoke.sh diperbarui.
- Dependency server SMTP, Spring Security untuk sesi dashboard, Thymeleaf, Springdoc, Testcontainers, security-test dan deklarasi mail yang redundan dilepas. WebMVC, JDBC, Flyway, Actuator, starter Mail serta driver PostgreSQL dipertahankan.
