# Diagnosis

| Gejala | Pemeriksaan |
|---|---|
| Startup gagal | Pastikan schema delivery ada, Flyway dapat membuat tabel, kunci terdekode 32 byte, secret webhook valid, DB_PASSWORD tersedia. |
| Koneksi timeout | Bandingkan rute dari host dan namespace Dokploy. Jalankan tes psql pada panduan deployment. |
| Health DOWN | Periksa PostgreSQL dan pool. Health UP tetap memerlukan satu profil aktif default untuk mengirim. |
| 401 | Periksa perbedaan waktu, secret dan raw body yang diteruskan proxy. |
| 400 | Periksa aksi, penerima, token yang tersedia dan SUPABASE_URL tanpa mencatat payload. |
| 409 | Lihat metadata hook_receipt dan periksa kondisi lost reply. |
| 429 | Tinjau jumlah event valid dalam satu menit terakhir. |
| 502 | Periksa default, hostname publik, pasangan port/TLS, dukungan autentikasi, kunci enkripsi, identitas pengirim serta timeout provider. |

Gunakan query terbatas berikut dari sesi psql ke smtp_service.

```sql
SELECT name, port, encryption_type, is_active, is_default, updated_at
FROM delivery.smtp_profile ORDER BY updated_at DESC;
SELECT state, count(*) FROM delivery.hook_receipt
WHERE created_at > now() - interval '1 hour' GROUP BY state;
SELECT version, success FROM delivery.flyway_schema_history ORDER BY installed_rank;
```
