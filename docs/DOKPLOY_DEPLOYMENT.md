# Dokploy dan PostgreSQL native

## Prasyarat jaringan

PostgreSQL 17 pada Debian menerima 5432 di loopback dan 100.74.208.96. DB_HOST=100.74.208.96 berhasil dari host. Pemeriksaan dari namespace dokploy-network menuju IP ini mengalami timeout. Rute saat audit memakai docker_gwbridge dengan sumber 172.18.0.3. Alamat task dapat berubah. Aturan host untuk extapp saat ini hanya mencakup loopback dan jaringan privat Tailscale.

Sebelum deploy, minta operator jaringan menelusuri jalur dari task ke listener privat. Verifikasi alamat sumber yang benar setelah routing/NAT. Jika memerlukan perubahan, minta persetujuan untuk jalur privat dan akses SCRAM yang dibatasi ke smtp_service, extapp dan sumber layanan terisolasi. Hindari membuka 5432 publik atau memberi akses seluruh bridge bersama. Pertahankan dokploy-network untuk Traefik. Jika operator memilih konektor privat lain, sesuaikan DB_HOST dengan alamat yang lolos tes.

Verifikasi dari lingkungan dengan jalur jaringan yang sama memakai prompt tersembunyi.

```sh
psql -X -W -h 100.74.208.96 -p 5432 -U extapp -d smtp_service -c 'SELECT current_user, current_database(), count(*) FROM delivery.smtp_profile'
```

## Environment aplikasi

| Nama | Isi |
|---|---|
| SERVER_PORT | 8080 |
| DB_HOST | 100.74.208.96 setelah akses privat terverifikasi |
| DB_PORT / DB_NAME / DB_USERNAME | 5432 / smtp_service / extapp |
| DB_PASSWORD | Rahasia existing dari pengelola kredensial |
| SMTP_ENCRYPTION_KEY | Base64 standar dari 32 byte acak. Buat sekali dengan `openssl rand -base64 32` di terminal privat dan simpan di vault |
| SUPABASE_SEND_EMAIL_HOOK_SECRET | Secret HTTP Send Email Hook lengkap dari proyek terkait |
| SUPABASE_URL | Origin HTTPS proyek, misalnya https://project-ref.supabase.co untuk tautan verifikasi |
| SMTP_CONNECT_TIMEOUT | 5000 ms |
| SMTP_READ_TIMEOUT / SMTP_WRITE_TIMEOUT | 10000 ms masing-masing |
| LOG_LEVEL | INFO |

Gunakan nilai yang sama pada setiap replika. Isikan secret saat runtime. Build hanya membutuhkan pom.xml, src/main dan ops/health.sh. Simpan salinan kunci terpisah dari backup database.

## Setelah persetujuan deployment

1. Periksa konektivitas di atas, buat profil SMTP dan pastikan hook secret sudah tersedia. Pastikan branch yang dipilih tidak melakukan deployment otomatis sebelum persetujuan.
2. Buat Application dari repository Git yang disetujui. Pilih build Dockerfile, konteks root, path Dockerfile. Alternatif Compose memakai file docker-compose.yml serta .env yang dibuat Dokploy dari environment aplikasi.
3. Atur environment, satu replika awal, masa berhenti minimal 40 detik dan akses ke dokploy-network. Port container HTTP 8080. Image berjalan sebagai 10001. Periksa headroom heap dan native memory saat menyesuaikan limit.
4. Jalankan deploy manual. Periksa Flyway V1, status health dan jumlah default aktif. Pada menu Domains, atur host smtp.akmadnudin.com, path / dan container port 8080 untuk penerusan lewat Traefik.
5. Selesaikan panduan Cloudflare dan Supabase. Jika perlu rollback, nonaktifkan hook melalui operator, pulihkan image kompatibel dengan schema delivery dan cek health. Pertahankan hook_receipt selama pemulihan.

[Dokploy Domains](https://docs.dokploy.com/docs/core/domains)
