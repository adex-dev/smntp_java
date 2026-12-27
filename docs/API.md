# HTTP

## POST /api/v1/send-otp

Gunakan application/json dengan batas 64 KiB. Kirim header webhook-id, webhook-timestamp dalam detik Unix dan webhook-signature. Format signature ialah v1, diikuti Base64 HMAC-SHA256 atas id, titik, timestamp, titik dan byte JSON asli. Verifikasi terjadi sebelum pemrosesan JSON. Semua pengaturan SMTP berasal dari database.

Field yang dipakai adalah user.email, user.new_email, email_data.email_action_type, token, token_hash, token_new, token_hash_new dan redirect_to dalam email_data. Hook harus memasok token atau hash yang dapat digunakan. Tautan memakai origin HTTPS SUPABASE_URL.

| HTTP | Makna |
|---|---|
| 200 dengan {} | SMTP menerima pesan atau ID sudah sent |
| 400 / 401 | Data tidak didukung atau signature dan waktu gagal |
| 409 | ID masih diklaim atau pengiriman sebelumnya gagal |
| 413 / 415 | Body terlalu besar atau tipe konten keliru |
| 429 | Batas event valid per menit tercapai |
| 500 / 502 | Kegagalan internal atau pengiriman gagal/tidak pasti |

Error berbentuk `{"error":{"http_code":502,"message":"Email delivery request failed"}}`. Aplikasi tidak menjadwalkan pengiriman ulang. Gunakan ID yang sama untuk duplikat.

## GET /actuator/health

HTTP 200 dengan status UP mencakup koneksi database. Pengujian autentikasi SMTP memerlukan transaksi terpisah. Batasi health check ke jaringan internal.

[Kontrak hook Supabase](https://supabase.com/docs/guides/auth/auth-hooks) · [Send Email](https://supabase.com/docs/guides/auth/auth-hooks/send-email-hook)
