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

## POST /api/v1/smtp-profiles

Membuat satu baris baru di `delivery.smtp_profile`. Endpoint admin ini menerima JSON maksimal 64 KiB dan memerlukan header `Authorization: Bearer <SMTP_PROFILE_ADMIN_TOKEN>`. Gunakan token khusus yang dibuat dengan `openssl rand -hex 32`. Simpan token di secret manager backend dan Dokploy. Batasi jalur ini ke administrator berizin melalui koneksi privat atau HTTPS. Router Traefik publik untuk webhook hanya meneruskan POST /api/v1/send-otp.

```json
{
  "name": "gmail",
  "host": "smtp.gmail.com",
  "port": 587,
  "username": "akun@example.com",
  "password": "<password SMTP dari form admin>",
  "auth_enabled": true,
  "encryption_type": "STARTTLS",
  "sender_email": "akun@example.com",
  "sender_name": "Tim Akun",
  "reply_to": null,
  "is_active": true,
  "is_default": true
}
```

- Nama wajib unik. Gunakan angka untuk port, boolean untuk ketiga flag dan `STARTTLS` atau `SSL_TLS` untuk enkripsi. Host dan port harus cocok persis dengan satu entri `SMTP_PROFILE_ALLOWED_ENDPOINTS` yang diatur operator.
- `auth_enabled` default true. Sertakan username dan password bila aktif. Jika false, hilangkan kedua field atau pakai null. `sender_name` dan `reply_to` opsional.
- `is_active` default true, `is_default` default false. Pilih keduanya true agar aplikasi memakai profil baru mulai request berikutnya. Pengalihan default berlangsung dalam satu transaksi. Request gagal mempertahankan profil sebelumnya.
- Server membuat UUID dan timestamp serta mengenkripsi password menjadi `password_encrypted` dengan AES-256-GCM. Request yang menyertakan kolom internal atau field tak dikenal ditolak. Pembuatan profil hanya menyimpan pengaturan. Lakukan pengujian pengiriman terpisah untuk memeriksa autentikasi provider.

Respons sukses HTTP 201:

```json
{"id":"fac3efab-86ea-43aa-aaeb-a450015d7d8a","name":"gmail","is_active":true,"is_default":true}
```

| Status | Diagnosis |
|---|---|
| 400 | Format, nilai atau kombinasi field tidak valid |
| 401 | Token admin salah atau hilang |
| 403 | Host dan port belum diizinkan |
| 404 | API belum diaktifkan atau route tidak tersedia |
| 409 | Nama profil sudah terdaftar |
| 413 / 415 | Body terlalu besar atau Content-Type berbeda |
| 500 | Penyimpanan gagal |

### Postman Desktop

1. Setelah aplikasi diperbarui dan dua variabel admin diatur, buat koneksi privat dari komputer operator. Sesuaikan alamat SSH dan alamat bind server jika berbeda.

   ```sh
   ssh -N -L 127.0.0.1:18080:172.18.0.1:8080 root@alamat-ssh-server
   ```

2. Import [koleksi pembuatan profil](smtp-profile.postman_collection.json). Buka Variables koleksi, isi `username`, `sender_email`, serta nama profil. Sesuaikan host, port, TLS, dan pilihan default. Contoh pertama memakai Gmail dan akan mengaktifkan default.
3. Dalam [Postman Vault](https://learning.postman.com/docs/tests-and-scripts/write-scripts/postman-sandbox-reference/pm-vault/), isi `SMTP_PROFILE_ADMIN_TOKEN` dan `SMTP_PASSWORD`, lalu izinkan script koleksi mengakses Vault. Untuk Gmail gunakan App Password.
4. Klik Send sekali. Script membuat JSON dan header Bearer untuk `http://127.0.0.1:18080/api/v1/smtp-profiles`. Periksa HTTP 201 dan simpan ID hasilnya. Tutup tunnel setelah selesai.

### Integrasi form frontend

Kirim data form ke handler admin di backend frontend. Verifikasi sesi admin dan perlindungan CSRF di handler tersebut. Backend meneruskan JSON ke Java melalui alamat privat tetap. Simpan token hanya di environment server. Contoh berikut berjalan di backend yang memiliki akses ke host aplikasi melalui jaringan privat.

```js
async function createSmtpProfile(form) {
  const response = await fetch(new URL('/api/v1/smtp-profiles', process.env.DELIVERY_INTERNAL_URL), {
    method: 'POST',
    redirect: 'error',
    headers: {
      'Content-Type': 'application/json',
      Authorization: 'Bearer ' + process.env.SMTP_PROFILE_ADMIN_TOKEN
    },
    body: JSON.stringify(form)
  });
  return { status: response.status, data: await response.json() };
}
```

Di host aplikasi, gunakan `DELIVERY_INTERNAL_URL=http://172.18.0.1:8080` jika alamat tersebut telah diuji dari proses backend. Untuk backend di mesin lain gunakan tunnel privat atau HTTPS terautentikasi. Kosongkan input password setelah sukses dan matikan pencatatan body di backend dan proxy. Jangan menaruh token admin di JavaScript browser, build frontend atau aplikasi mobile.
