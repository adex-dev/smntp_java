# Profil SMTP

Untuk menambahkan profil dengan form admin atau Postman, gunakan [POST /api/v1/smtp-profiles](API.md#post-apiv1smtp-profiles) dan [koleksi Postman](smtp-profile.postman_collection.json).

## Terminal

Gunakan terminal interaktif tepercaya dengan Java 21, DB_HOST, DB_PORT, DB_NAME, DB_USERNAME, DB_PASSWORD dan SMTP_ENCRYPTION_KEY yang sama dengan aplikasi. Untuk akses dari workstation berizin, buat tunnel sementara dan gunakan DB_HOST=127.0.0.1 dan DB_PORT=15432 pada sesi CLI lokal.

```sh
ssh -N -L 127.0.0.1:15432:127.0.0.1:5432 root@alamat-ssh-server
```

Ganti alamat-ssh-server dengan alias SSH server Debian. Di terminal kedua, muat rahasia melalui secret manager lalu jalankan perintah berikut dari repo.

```sh
DB_HOST=127.0.0.1 DB_PORT=15432 java -jar target/delivery.jar profile
```

| Prompt | Gmail | Custom |
|---|---|---|
| Name | gmail | outbound |
| Host | smtp.gmail.com | smtp.example.org |
| Port | 587 | 465 |
| TLS | STARTTLS | SSL_TLS |
| Username | alamat Gmail lengkap | username provider |
| Sender email | alamat pengirim terverifikasi | noreply@example.org |
| Sender name | Tim Akun | Tim Akun |
| Reply-To | kosong atau alamat dukungan | support@example.org |

Ketik YES untuk memilih default. Masukkan password hanya di prompt tersembunyi. Untuk Gmail gunakan App Password jika akun memenuhi syarat dan verifikasi dua langkah aktif. Gunakan nama yang sama dan isi ulang semua field untuk memperbarui profil. Nama berbeda menambahkan profil dan mengalihkan default secara atomik.

SMTP publik dengan sertifikat tepercaya mendukung STARTTLS wajib dan TLS implisit. Login PLAIN dan LOGIN berjalan di dalam TLS. Biarkan username kosong hanya untuk relay berizin tanpa autentikasi. Untuk tenant XOAUTH2 gunakan username berawalan `oauth2:` diikuti alamat dan masukkan access token pada prompt password. Rotasi token masih manual. Dukungan Gmail, Workspace, Outlook, Microsoft 365, Yahoo, Zoho, Brevo dan SES bergantung pada mekanisme serta kebijakan tenant. SES memerlukan kredensial SMTP regional. Contoh custom memakai domain ilustrasi.

[App Password Google](https://support.google.com/accounts/answer/185833)
