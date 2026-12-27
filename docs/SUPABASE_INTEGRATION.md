# Supabase Auth Send Email Hook

Setelah izin pengaktifan, buka Authentication → Hooks → Send Email. Pilih HTTP dan gunakan `https://smtp.akmadnudin.com/api/v1/send-otp`. Salin secret dengan prefix `v1,whsec_` ke SUPABASE_SEND_EMAIL_HOOK_SECRET melalui secret manager. Isi SUPABASE_URL dengan origin proyek Supabase, misalnya https://project-ref.supabase.co. Simpan daftar redirect yang diizinkan di Supabase. Terapkan environment ke layanan sebelum mengaktifkan hook.

Konfigurasi Send Email Hook mengalihkan email autentikasi ke aplikasi ini. Aktifkan setelah health UP, profile default siap dan endpoint publik menolak signature kosong. Uji dengan akun khusus setelah persetujuan pengiriman nyata. Supabase tetap mengelola pembuatan, masa berlaku dan verifikasi OTP.

## Aksi

- signup mengirim konfirmasi pendaftaran, recovery untuk reset, invite untuk undangan, magiclink untuk tautan masuk, reauthentication untuk kode verifikasi ulang. Permintaan OTP masuk dapat memakai magiclink. Email memuat token yang dipasok jika tersedia.
- email_change dengan konfirmasi ganda mengirim token dan token_hash_new ke user.email, lalu token_new dan token_hash ke user.new_email. Konfirmasi tunggal memakai alamat baru dengan token atau token_new dan token_hash.
- Aplikasi membuat tautan dari SUPABASE_URL, /auth/v1/verify dan token_hash yang diberikan. redirect_to di-encode sebagai parameter. Jika SUPABASE_URL kosong, hanya kode dari payload yang dapat ditampilkan. Isi origin untuk semua alur berbasis tautan.
- Hook HTTP memiliki anggaran sekitar lima detik termasuk retry. Ukur latensi provider di staging. Timeout SMTP bersifat per operasi. Batas bawaan dapat melampaui anggaran hook, terutama pada pengiriman ganda. Supabase dapat mengalami timeout walaupun provider kemudian menerima pesan.

[Send Email Hook](https://supabase.com/docs/guides/auth/auth-hooks/send-email-hook) · [Status, timeout dan retry](https://supabase.com/docs/guides/auth/auth-hooks) · [Template](https://supabase.com/docs/guides/auth/auth-email-templates)
