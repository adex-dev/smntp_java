# Dokploy dan PostgreSQL native

## Prasyarat jaringan

Gunakan Docker Compose dengan `network_mode: host` pada node Linux yang menjalankan PostgreSQL 17 native. Container berbagi namespace jaringan host. Dengan begitu `DB_HOST=127.0.0.1` mencapai PostgreSQL melalui loopback menggunakan autentikasi SCRAM. Mode ini juga memberi proses akses jaringan ke layanan lokal host lainnya.

HTTP memakai `SERVER_ADDRESS=172.18.0.1`, gateway privat docker_gwbridge yang terdeteksi saat audit. Verifikasi alamat ini sebelum deploy. Aplikasi hanya mengikat port 8080 ke alamat tersebut. Saat menjalankan JAR langsung dari workstation, gunakan `SERVER_ADDRESS=127.0.0.1`. Jika port 8080 sudah terpakai di alamat yang sama, pilih port kosong dan sesuaikan upstream Traefik.

Uji koneksi di host PostgreSQL dengan prompt password tersembunyi.

```sh
psql -X -W -h 127.0.0.1 -p 5432 -U extapp -d smtp_service -c 'SELECT current_user, current_database(), count(*) FROM delivery.smtp_profile'
```

## Environment aplikasi

| Nama | Isi |
|---|---|
| SERVER_ADDRESS | 172.18.0.1 (HTTP ke Traefik) |
| SERVER_PORT | 8080 |
| DB_HOST | 127.0.0.1 |
| DB_PORT / DB_NAME / DB_USERNAME | 5432 / smtp_service / extapp |
| DB_PASSWORD | Rahasia existing dari pengelola kredensial |
| SMTP_PROFILE_ADMIN_TOKEN | Token admin opsional, buat dengan `openssl rand -hex 32`, gunakan khusus backend dan operator |
| SMTP_PROFILE_ALLOWED_ENDPOINTS | Daftar host:port privat bagi operator, misalnya `smtp.gmail.com:587,smtp.gmail.com:465`. Jika token atau daftar kosong, API pembuatan profil nonaktif |
| SMTP_ENCRYPTION_KEY | Base64 standar dari 32 byte acak. Buat sekali dengan `openssl rand -base64 32` di terminal privat dan simpan di vault |
| SUPABASE_SEND_EMAIL_HOOK_SECRET | Secret HTTP Send Email Hook lengkap dari proyek terkait |
| SUPABASE_URL | Origin HTTPS proyek, misalnya https://project-ref.supabase.co untuk tautan verifikasi |
| SMTP_CONNECT_TIMEOUT | 5000 ms |
| SMTP_READ_TIMEOUT / SMTP_WRITE_TIMEOUT | 10000 ms masing-masing |
| LOG_LEVEL | INFO |

Isikan secret saat runtime. Build hanya membutuhkan pom.xml, src/main dan ops/health.sh. Simpan salinan kunci terpisah dari backup database.

## Setelah persetujuan deployment

1. Periksa konektivitas, buat profil SMTP dan pastikan hook secret sudah tersedia. Pilih node tempat PostgreSQL berjalan.
2. Buat layanan Docker Compose di Dokploy dengan sumber Git dan path `docker-compose.yml`. Isi environment aplikasi untuk file .env. Pastikan konfigurasi efektif memakai jaringan host dan Dokploy tidak menambahkan network lain ke service delivery.
3. Gunakan satu instance per pasangan IP dan port. Tunggu proses lama selesai sebelum memulai pengganti. Compose menetapkan waktu berhenti 40 detik dan UID 10001.
4. Periksa Flyway V1 dan jalankan `curl -fsS http://172.18.0.1:8080/actuator/health` dari host serta dari jaringan Traefik. Pastikan keduanya memberi status UP.
5. Setelah akses teruji, arahkan router Traefik untuk smtp.akmadnudin.com ke upstream HTTP eksplisit `http://172.18.0.1:8080` menggunakan konfigurasi dinamis yang disetujui operator. Discovery via nama container di dokploy-network membutuhkan jaringan bersama yang terpisah dari mode host ini.
6. Ikuti panduan Cloudflare dan Supabase. Untuk rollback, minta operator menonaktifkan hook, pulihkan image kompatibel dengan schema delivery dan periksa health. Pertahankan hook_receipt selama pemulihan.

[Dokploy Domains](https://docs.dokploy.com/docs/core/domains)
