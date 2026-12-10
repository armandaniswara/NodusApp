# Rencana Deployment Nodus ke VPS (InstaBox + GitHub Actions CI/CD)

Dokumen ini merinci rencana deployment produksi aplikasi **Nodus** (`armandaniswara/NodusApp`) ke VPS **InstaBox** (`instabox-keuangan-vps` / `m_agq3nh7tqnlwacgtdcba4schzu`) berdasarkan hasil pemeriksaan langsung kondisi server, alokasi port aktif, kapasitas penyimpanan, serta integrasi pipeline CI/CD GitHub Actions.

---

## 1. Hasil Audit Kondisi Aktual VPS

Pemeriksaan read-only pada `instabox-keuangan-vps` menunjukkan spesifikasi dan layanan aktif berikut:

- **Sistem & Resource**: Linux `6.18.60-instabox` (`x86_64`), `4 vCPU`, RAM `7.8 GiB` (`7.1 GiB` tersedia), Swap `4.0 GiB`.
- **Penyimpanan**:
  - Root disk (`/`): `16 GiB` total, **`8.4 GiB` tersisa** (`44%` terpakai).
  - Data disk (`/data`): `20 GiB` total, **`16 GiB` tersisa** (`21%` terpakai). Direktori home berada di `/data/home` (`~`).
- **Runtime Container**: Docker `29.8.2` dan Docker Compose `v5.7.0` sudah aktif tanpa memerlukan instalasi tambahan.
- **Direktori Target**: `/data/home/Nodus` (`~/Nodus`) sudah tersedia dan masih kosong.
- **Container & Port yang Sedang Berjalan (Wajib Tidak Terganggu)**:
  - `keuangan-postgres` (`postgres:16`) -> menggunakan port host **`0.0.0.0:5433 -> 5432/tcp`**.
  - `mcp-shared-memory` -> menggunakan port host **`0.0.0.0:8000 -> 8000/tcp`**.
  - `mcp-redis` (`redis:7-alpine`) -> hanya port internal container (`6379/tcp`), belum mengikat port host.
- **Eksposur Publik InstaBox**: Fitur `instabox-port` aktif (`enabled: true`, saat ini `ports: []`), yang menyediakan URL publik **HTTPS** (`https://...`) untuk port HTTP aplikasi.

---

## 2. Temuan Kritis Sebelum Deploy & Solusinya

1. **Bentrok Port PostgreSQL (`5433`)**
   - **Masalah**: Default `POSTGRES_PORT` Nodus di `docker-compose.yml` adalah `5433`, bentrok langsung dengan container `keuangan-postgres` yang sudah memakai `0.0.0.0:5433`.
   - **Solusi**: Atur `POSTGRES_PORT=5434` pada `/data/home/Nodus/.env` serta batasi binding port database, Redis, dan Kafka ke `127.0.0.1` di `docker-compose.yml` agar tidak terekspos keluar host dan tidak berbenturan dengan stack lain.
2. **Reverse Proxy HTTPS & Secure Cookie (`NODUS_TOKEN`)**
   - **Masalah**: `WebUiController` sudah mengaktifkan `cookie.setSecure(true)` (standar keamanan SonarCloud). Saat diakses di balik proxy HTTPS InstaBox (`instabox-port publish 8080`), Spring Boot memerlukan pembacaan header `X-Forwarded-Proto` agar redirect login (`/ui`) dan URL Swagger UI tetap memakai skema `https://`.
   - **Solusi**: Tambahkan `server.forward-headers-strategy=framework` pada `src/main/resources/application.properties`.
3. **Logging SQL `DEBUG` / `TRACE` di Produksi**
   - **Masalah**: `application.properties` masih mengunci `logging.level.org.hibernate.SQL=DEBUG` dan `BasicBinder=TRACE` tanpa variabel environment, yang berisiko memenuhi sisa ruang root disk (`8.4 GiB`) dan mencatat parameter query ke log container.
   - **Solusi**: Parameterisasi level log Hibernate di `application.properties` (`${HIBERNATE_SQL_LOG_LEVEL:WARN}` dan `${HIBERNATE_BIND_LOG_LEVEL:WARN}`) serta batasi rotasi log Docker (`json-file` `max-size: 10m`, `max-file: 3`) di `docker-compose.yml`.
4. **Efisiensi Disk VPS (`8.4 GiB` Tersisa di `/`)**
   - **Masalah**: Menjalankan build multi-stage Maven berulang kali di dalam VPS menghabiskan cache Docker BuildKit di root disk `/`.
   - **Solusi**: Tambahkan pembersihan `docker image prune -f` dan `docker builder prune -f --filter "until=24h"` pada skrip deploy CI/CD sehingga ruang root disk tetap terjaga.

---

## 3. Tahapan Pelaksanaan Deployment

### Tahap 1: Penyesuaian Konfigurasi Produksi di Repository
1. Perbarui `src/main/resources/application.properties`:
   - Tambahkan `server.forward-headers-strategy=framework`.
   - Ubah level log Hibernate agar dapat dikontrol lewat environment variable (default aman `INFO`/`WARN` saat di container produksi).
2. Perbarui `docker-compose.yml`:
   - Gunakan binding loopback `127.0.0.1` secara default untuk port infrastruktur internal (`postgres`, `redis`, `kafka`) agar aman di lingkungan shared VPS, sementara `app` (`8080`) dan `kafka-ui` (`8085`) siap dipublikasikan lewat `instabox-port`.
   - Tambahkan konfigurasi rotasi log container (`max-size: "10m"`, `max-file: "3"`).
   - Teruskan variabel `DEMO_SEED_KEY` ke service `app`.
3. Perbarui `.github/workflows/ci-cd.yml`:
   - Pastikan skrip deploy SSH membersihkan image/builder cache lama (`docker image prune -f`) dan menunggu status `healthy` pada container `nodus-app` sebelum menandai job GitHub Actions sukses.

### Tahap 2: Setup Awal & Hardening `.env` di VPS (`/data/home/Nodus`)
1. Clone repository `https://github.com/armandaniswara/NodusApp.git` ke `/data/home/Nodus`.
2. Buat file `/data/home/Nodus/.env` (permission `chmod 600 .env`, tidak di-commit ke Git) dengan nilai produksi yang terisolasi dari `keuangan`:
   - `APP_PORT=8080`
   - `POSTGRES_PORT=5434` *(menghindari bentrok dengan `keuangan-postgres` di `5433`)*
   - `REDIS_PORT=6380` *(menghindari potensi bentrok Redis masa depan di `6379`)*
   - `KAFKA_PORT=9092`
   - `KAFKA_UI_PORT=8085`
   - `POSTGRES_DB=nodus`
   - `POSTGRES_USER=nodus_admin`
   - `POSTGRES_PASSWORD=<random-32-chars>`
   - `POSTGRES_HOST_AUTH_METHOD=scram-sha-256`
   - `JWT_SECRET=<random-64-hex-chars-256-bit>`
   - `DEMO_SEED_KEY=<custom-demo-password>`
   - `SPRING_JPA_SHOW_SQL=false`
   - `SWAGGER_UI_ENABLED=true`

### Tahap 3: Menjalankan Stack Nodus & Publikasi URL HTTPS InstaBox
1. Jalankan `docker compose up -d --build` di `/data/home/Nodus`.
2. Pastikan ke-5 container Nodus berstatus `Up (healthy)` tanpa mengganggu `keuangan-postgres`, `mcp-redis`, dan `mcp-shared-memory`:
   - `nodus-postgres` (`5434 -> 5432`)
   - `nodus-redis` (`6380 -> 6379`)
   - `nodus-kafka` (`9092 -> 9092`)
   - `kafka-ui` (`8085 -> 8080`)
   - `nodus-app` (`8080 -> 8080`)
3. Publikasikan aplikasi ke internet menggunakan fitur HTTPS bawaan InstaBox:
   - Aplikasi utama Nodus (publik HTTPS): `instabox-port publish 8080`
   - Kafka UI (opsional, URL privat bertoken): `instabox-port publish 8085 --private`

### Tahap 4: Integrasi Continuous Deployment (GitHub Actions -> VPS)
1. Konfigurasi di GitHub (**Settings -> Secrets and variables -> Actions**):
   - **Secrets**:
     - `VPS_HOST` = `ssh.instabox.sh`
     - `VPS_USER` = `<token-instabox-ibssh_...>`
     - `VPS_PORT` = `2222`
     - *(Pastikan `VPS_SSH_KEY` dihapus)*
   - **Variables**:
     - `VPS_APP_DIR` = `~/Nodus`
     - `SONAR_ORGANIZATION` = `armandaniswara`
2. Push perubahan konfigurasi Tahap 1 ke branch `main` untuk memicu ketiga job CI/CD sekaligus:
   - **Job 1**: `Build, Test & Static Analysis` (Maven Test + JaCoCo + SonarQube Cloud + Snyk Open Source & Code).
   - **Job 2**: `Build & Push Docker Image` (GHCR + Snyk Container Scan).
   - **Job 3**: `Deploy to VPS` (SSH otomatis ke `~/Nodus`, `git reset --hard origin/main`, rebuild & restart container, verifikasi healthcheck).

---

## 4. Checklist Verifikasi Akhir & Pasca-Deploy

1. **Isolasi Layanan**: Pastikan `keuangan-postgres`, `mcp-shared-memory`, dan `mcp-redis` tetap berjalan normal tanpa restart atau gangguan port.
2. **Healthcheck & Migrasi Flyway**: Pastikan endpoint `/v3/api-docs` dan `/swagger-ui.html` merespons `200 OK` dan seluruh migrasi database (`V1` s/d migrasi terbaru) sukses dijalankan pada `nodus-postgres`.
3. **Uji End-to-End HTTPS**:
   - Buka URL HTTPS hasil `instabox-port publish 8080`.
   - Uji login email-only pada halaman `/ui/login`, pastikan cookie `NODUS_TOKEN` (`HttpOnly`, `Secure`) tersimpan dan dashboard `/ui` terbuka normal.
   - Uji pembuatan/pembacaan Buku, Bab, Halaman, serta koneksi broker `local` pada Kafka UI.
4. **Rotasi Token Keamanan**: Setelah seluruh pipeline hijau, rotasi token SSH InstaBox lama yang sempat tampil di screenshot dengan token baru (`+ Create token`), lalu perbarui secret `VPS_USER` di GitHub.
