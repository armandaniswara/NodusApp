# Nodus - Dokumentasi Teknis

Nodus adalah aplikasi manajemen dokumentasi teknis hierarkis berbasis Spring Boot dan PostgreSQL. Aplikasi ini menyediakan REST API (28 endpoint terdokumentasi di OpenAPI 3 / Swagger UI) serta Web UI server-rendered (Thymeleaf + HTMX) dalam satu repositori dan satu proses deploy.

---

## Daftar Isi

1. [Tujuan dan Ruang Lingkup Aplikasi](#1-tujuan-dan-ruang-lingkup-aplikasi)
2. [Struktur Repositori dan Arsitektur Aplikasi](#2-struktur-repositori-dan-arsitektur-aplikasi)
3. [ERD dan Penjelasan Model Data](#3-erd-dan-penjelasan-model-data)
4. [Dokumentasi REST API dan Swagger UI](#4-dokumentasi-rest-api-dan-swagger-ui)
5. [Daftar Environment Variable](#5-daftar-environment-variable)
6. [Menjalankan Aplikasi Secara Lokal](#6-menjalankan-aplikasi-secara-lokal)
7. [Build dan Deployment Menggunakan Docker Compose](#7-build-dan-deployment-menggunakan-docker-compose)
8. [Panduan Penggunaan Aplikasi](#8-panduan-penggunaan-aplikasi)
9. [Backup, Restore, dan Penanganan Masalah Dasar](#9-backup-restore-dan-penanganan-masalah-dasar)
10. [Keterbatasan Implementasi dan Pekerjaan yang Belum Selesai](#10-keterbatasan-implementasi-dan-pekerjaan-yang-belum-selesai)

---

## 1. Tujuan dan Ruang Lingkup Aplikasi

Nodus membantu tim engineering menyusun, mengurutkan, dan mencari dokumentasi teknis dalam struktur dokumentasi empat tingkat: `Book > Chapter > Page > Object` (blok konten Markdown).

### Ruang Lingkup Fitur

- Login menggunakan nama user atau email untuk memperoleh Bearer token (TTL 24 jam) pada REST API, serta cookie `HttpOnly` (`NODUS_TOKEN`) pada Web UI.
- Operasi CRUD penuh, deskripsi opsional (`Book`, `Chapter`, `Page`), dan pengurutan ulang posisi (`position`) dengan drag-and-drop untuk `Book`, `Chapter`, `Page`, dan `Object`.
- Kontrol akses multi-user: semua pengguna login dapat membaca dan mencari seluruh `Book` aktif, sementara operasi tulis (ubah, tambah turunan, urutkan ulang, hapus) hanya diizinkan bagi pemilik `Book`. Pengguna lain menerima `403 Forbidden` pada REST API dan tampilan baca saja pada Web UI.
- Soft delete berjenjang: menghapus `Book`, `Chapter`, atau `Page` mengisi `deleted_at` pada induk beserta seluruh turunannya sehingga baris database tetap tersimpan dan otomatis disembunyikan dari daftar maupun pencarian.
- Pencarian Full-Text lintas `Book`, `Chapter`, `Page`, dan isi Markdown `Object` memakai indeks GIN PostgreSQL (`to_tsvector('simple', ...)`) dengan filter tipe entitas dan `bookId`.
- Web UI Thymeleaf + HTMX berpalet LPS Gold & Charcoal (Mode Terang dan Mode Gelap, tipografi tunggal **Open Sans**), layout 3 kolom sticky (sidebar kiri Buku dengan scroll independen, area baca tengah dengan edit inline & navigasi **Sebelumnya / Selanjutnya** antar buku, serta sidebar kanan **Daftar Isi** 3 tingkat dengan scroll-spy), responsif untuk desktop, tablet, dan mobile, dengan rute Web UI disembunyikan dari OpenAPI lewat `@Hidden`.

### Stack Teknologi

| Komponen | Teknologi / Versi |
| :--- | :--- |
| Bahasa & Runtime | Java 25 (`eclipse-temurin:25`) |
| Framework Backend | Spring Boot `4.1.2` (Web MVC, Data JPA, Validation, Thymeleaf) |
| ORM & Database | Hibernate ORM `7.4`, PostgreSQL `17` (`postgres:17-alpine`) |
| Migrasi Skema | Flyway (`spring-boot-starter-flyway`, `flyway-database-postgresql`, `V1` - `V5`) |
| Dokumentasi API | SpringDoc OpenAPI `3.2.0` (Swagger UI & `/v3/api-docs`) |
| Frontend Web UI | Thymeleaf, CSS mandiri (`nodus.css`), JavaScript vanilla (`nodus.js`), HTMX |
| Pengujian | JUnit 5, Mockito, AssertJ, Spring MockMvc (`85` test pada `16` kelas, termasuk `SmokeTest` & `MarkdownServiceTest`) |
| Containerization | Docker multi-stage build & Docker Compose v2 |

---

## 2. Struktur Repositori dan Arsitektur Aplikasi

### Struktur Direktori

```text
nodus/
|-- Dockerfile                              # Multi-stage build (JDK 25 Alpine -> JRE 25 Alpine)
|-- docker-compose.yml                      # Stack layanan app + postgres dengan health check & volume
|-- .dockerignore                           # Pengecualian build context Docker
|-- .env.example                            # Template environment variable untuk Docker Compose
|-- pom.xml                                 # Konfigurasi Maven, dependensi, dan plugin build
|-- mvnw / mvnw.cmd                         # Maven Wrapper (Linux/macOS & Windows)
|-- DESIGN.md                               # Dokumentasi sistem desain Web UI dan rasio kontras WCAG AA
|-- Endpoint.md                             # Ringkasan daftar 28 endpoint REST API
|-- src/
|   |-- main/
|   |   |-- java/com/example/nodus/
|   |   |   |-- NodusApplication.java       # Entry point Spring Boot
|   |   |   |-- config/                     # AuthInterceptor, DataSeeder, OpenApiConfig, WebMvcConfig
|   |   |   |-- controller/                 # 6 REST controller (Auth, Book, Chapter, Page, Object, Search)
|   |   |   |-- dto/                        # Request/response Java records dan PagedResponse
|   |   |   |-- entity/                     # Entitas JPA: User, Book, Chapter, Page, Object
|   |   |   |-- exception/                  # Custom exceptions, ApiErrorResponse, GlobalExceptionHandler
|   |   |   |-- repository/                 # Spring Data JPA repositories & query locking FOR UPDATE
|   |   |   |-- service/                    # Business logic, ownership check, reorder, FTS SearchService
|   |   |   `-- web/                        # WebUiController (@Controller, @Hidden dari OpenAPI)
|   |   `-- resources/
|   |       |-- application.properties      # Konfigurasi aplikasi dengan placeholder env variable
|   |       |-- db/migration/               # Skrip SQL Flyway (V1 - V5)
|   |       |-- static/favicon.ico          # Favicon multi-ukuran emblem LPS
|   |       |-- static/css/nodus.css        # Stylesheet Web UI (Mode Terang & Mode Gelap)
|   |       |-- static/img/                 # Logo LPS navbar (putih) dan ikon favicon PNG
|   |       |-- static/js/nodus.js          # Edit inline, Markdown render, drag-and-drop, outline scroll-spy, profil dropdown
|   |       `-- templates/                  # Template Thymeleaf (layout, login, books, chapters, pages, search)
|   `-- test/
|       `-- java/com/example/nodus/
|           |-- NodusApplicationTests.java
|           |-- RestApiIntegrationTest.java # Pengujian integrasi 28 endpoint, RBAC, dan OpenAPI
|           |-- SmokeTest.java              # 5 skenario smoke test end-to-end Web UI & REST API
|           |-- config/                     # AuthInterceptorTest
|           |-- exception/                  # GlobalExceptionHandlerTest
|           |-- service/                    # Auth, Book, Chapter, Page, Object, Search, CurrentUser, ServiceSupport
|           `-- web/                        # WebUiControllerTest & WebUiControllerUnitTest
```

### Diagram Arsitektur

```mermaid
flowchart LR
    Browser["Browser (Web UI)"] --> WebCtrl["WebUiController (Cookie NODUS_TOKEN + Thymeleaf)"]
    RestClient["REST Client / Swagger UI"] --> AuthInt["AuthInterceptor (Bearer Token)"]
    AuthInt --> RestCtrl["REST Controllers (28 Endpoint)"]
    WebCtrl --> Services["Service Layer (Transaksi, Ownership Guard, Reorder)"]
    RestCtrl --> Services
    Services --> Repos["JPA Repositories (Pessimistic Lock FOR UPDATE)"]
    Services --> Jdbc["NamedParameterJdbcTemplate (Full-Text Search)"]
    Repos --> PG["PostgreSQL 17 (Volume postgres_data)"]
    Jdbc --> PG
    Flyway["Flyway Migration (V1 - V5)"] --> PG
```

### Pola Arsitektur Utama

- Controller hanya menangani validasi HTTP input/output dan delegasi ke Service layer. REST API dan Web UI berbagi service yang sama sehingga aturan kepemilikan, validasi slug, soft delete, dan pengurutan tidak pernah menyimpang.
- Operasi penambahan item dan `reorder` mengunci baris induk di PostgreSQL memakai pessimistic write lock (`findActiveByIdForUpdate`) agar perhitungan `MAX(position) + 1` dan pembaruan posisi aman dari race condition.
- `ServiceSupport.assertBookOwner(book, actorUserId)` memverifikasi kepemilikan `Book` pada setiap operasi tulis di `BookService`, `ChapterService`, `PageService`, dan `ObjectService`.
- Saat startup, Flyway menjalankan migrasi skema terlebih dahulu, lalu `DataSeeder` (`ApplicationRunner`) memastikan kompatibilitas indeks dan menyiapkan dua akun demo (`Arman Daniswara` dan `Rina Kusuma`).

---

## 3. ERD dan Penjelasan Model Data

### Entity Relationship Diagram (ERD)

```mermaid
erDiagram
    users ||--o{ books : "owns (user_id)"
    users ||--o{ chapters : "creates (created_by)"
    users ||--o{ pages : "creates (created_by)"
    users ||--o{ objects : "creates (created_by)"
    books ||--o{ chapters : "contains (book_id)"
    chapters ||--o{ pages : "contains (chapter_id)"
    pages ||--o{ objects : "contains (page_id)"

    users {
        bigint id PK
        varchar_20 name UK
        varchar_50 email UK
        varchar_100 password
        timestamp created_at
        timestamp updated_at
        timestamp deleted_at
    }

    books {
        bigint id PK
        bigint user_id FK
        varchar_200 title
        varchar_200 slug UK
        text description
        int position
        timestamp created_at
        timestamp updated_at
        timestamp deleted_at
    }

    chapters {
        bigint id PK
        bigint book_id FK
        bigint created_by FK
        varchar_200 title
        text description
        int position
        timestamp created_at
        timestamp updated_at
        timestamp deleted_at
    }

    pages {
        bigint id PK
        bigint chapter_id FK
        bigint created_by FK
        varchar_200 title
        text description
        int position
        timestamp created_at
        timestamp updated_at
        timestamp deleted_at
    }

    objects {
        bigint id PK
        bigint page_id FK
        bigint created_by FK
        text content_md
        int position
        timestamp created_at
        timestamp updated_at
        timestamp deleted_at
    }
```

### Penjelasan Entitas dan Aturan Skema

| Tabel | Peran | Constraint & Indeks Penting |
| :--- | :--- | :--- |
| `users` | Akun pemilik dan pembuat konten dokumentasi. | `name` (`VARCHAR(20)`) dan `email` (`VARCHAR(50)`) unik; indeks `idx_users_email`. |
| `books` | Koleksi dokumentasi tingkat teratas milik satu user (`user_id`). | Partial unique index `uq_books_slug_active ON books(slug) WHERE deleted_at IS NULL` (slug Book yang sudah soft delete boleh dipakai kembali); indeks GIN `idx_books_title_fts`. |
| `chapters` | Bab pengelompokan halaman di dalam satu `Book` (`book_id`). | `ON DELETE CASCADE` dari `books`; `position` menentukan urutan tampil; indeks GIN `idx_chapters_title_fts`. |
| `pages` | Halaman dokumentasi di dalam satu `Chapter` (`chapter_id`). | `ON DELETE CASCADE` dari `chapters`; `position` menentukan urutan tampil; indeks GIN `idx_pages_title_fts`. |
| `objects` | Blok konten Markdown (`content_md`) berurutan di dalam satu `Page` (`page_id`). | `ON DELETE CASCADE` dari `pages`; mendukung `deleted_at` (ditambahkan di migrasi `V2`); indeks GIN `idx_objects_content_fts`. |

### Migrasi Flyway

Skrip migrasi berada di `src/main/resources/db/migration/` dan dicatat di tabel `flyway_schema_history`:

1. `V1__initial_schema.sql`: Membuat ekstensi `uuid-ossp`, kelima tabel utama, foreign key, dan indeks B-Tree awal.
2. `V2__rest_api_indexes_and_soft_delete.sql`: Menyelaraskan tipe `objects.id` ke `BIGSERIAL`, menambahkan kolom `objects.deleted_at`, mengganti unique constraint slug penuh dengan partial unique index, serta membuat 4 indeks GIN Full-Text Search.
3. `V3__swap_books_and_chapters_hierarchy.sql`: Riwayat migrasi penukaran tabel `books` dan `chapters` tanpa kehilangan data.
4. `V4__revert_chapters_and_books_hierarchy.sql`: Mengembalikan tabel, constraint, sequence, kolom foreign key, dan indeks antara `chapters` dan `books` tanpa kehilangan data ke hierarki asli `users -> books -> chapters -> pages -> objects`.
5. `V5__add_description_to_chapters_and_pages.sql`: Menambahkan kolom opsional `description TEXT` pada tabel `chapters` dan `pages`.

Saat aplikasi berjalan terhadap database existing yang belum memiliki `flyway_schema_history`, properti `spring.flyway.baseline-on-migrate=true` dan `spring.flyway.baseline-version=1` membuat baseline versi `1` lalu langsung menjalankan migrasi `V2` hingga `V5`. Pada database baru yang masih kosong, Flyway menjalankan `V1` sampai `V5` secara berurutan.

---

## 4. Dokumentasi REST API dan Swagger UI

### Alamat Dokumentasi Interaktif

- **Swagger UI:** `http://localhost:8080/swagger-ui.html`
- **Spesifikasi OpenAPI 3 (JSON):** `http://localhost:8080/v3/api-docs`
- **Ringkasan daftar endpoint:** [Endpoint.md](Endpoint.md)

Seluruh endpoint selain `POST /auth/login` membutuhkan header `Authorization: Bearer <token>`. Route Web UI (`/`, `/login`, `/ui/**`) diberi anotasi `@Hidden` sehingga tidak tercampur dalam kontrak OpenAPI (tepat 28 operasi REST API).

### Daftar Lengkap 28 Endpoint REST API

#### Auth (3 Endpoint)

| Method | Path | Akses | Status | Deskripsi |
| :--- | :--- | :--- | :---: | :--- |
| `POST` | `/auth/login` | Publik | `200` | Login dengan `email` dan `password`, mengembalikan Bearer token JWT dan profil user. |
| `POST` | `/auth/logout` | Login | `204` | Mencabut Bearer token aktif. |
| `GET` | `/me` | Login | `200` | Mengambil profil user yang sedang login. |

#### Books (6 Endpoint)

| Method | Path | Akses | Status | Deskripsi |
| :--- | :--- | :--- | :---: | :--- |
| `GET` | `/books` | Login | `200` | Daftar seluruh Book aktif dengan pagination (`?page=1&size=20`, maks `size=100`); Book milik user login tampil lebih dulu. |
| `POST` | `/books` | Login | `201` | Membuat Book baru (`title`, `slug` opsional otomatis dibuat dari judul, `description` opsional). |
| `GET` | `/books/{book_id}` | Login | `200` | Mengambil detail satu Book. |
| `PATCH` | `/books/{book_id}` | Pemilik | `200` | Mengubah sebagian field Book (`title`, `slug`, `description`). |
| `DELETE` | `/books/{book_id}` | Pemilik | `204` | Soft delete Book beserta seluruh Chapter, Page, dan Object di dalamnya. |
| `PUT` | `/books/reorder` | Pemilik | `204` | Mengurutkan ulang seluruh Book aktif milik user (`{"ids": [...]}`). |

#### Chapters (6 Endpoint)

| Method | Path | Akses | Status | Deskripsi |
| :--- | :--- | :--- | :---: | :--- |
| `GET` | `/books/{book_id}/chapters` | Login | `200` | Daftar Chapter aktif dalam Book (`?page=1&size=20`). |
| `POST` | `/books/{book_id}/chapters` | Pemilik | `201` | Menambahkan Chapter baru (`title`, `description` opsional) di posisi terakhir Book. |
| `GET` | `/chapters/{chapter_id}` | Login | `200` | Mengambil detail satu Chapter. |
| `PATCH` | `/chapters/{chapter_id}` | Pemilik | `200` | Mengubah `title` dan/atau `description` Chapter. |
| `DELETE` | `/chapters/{chapter_id}` | Pemilik | `204` | Soft delete Chapter beserta Page dan Object turunannya. |
| `PUT` | `/books/{book_id}/chapters/reorder` | Pemilik | `204` | Mengurutkan ulang seluruh Chapter aktif dalam Book. |

#### Pages (6 Endpoint)

| Method | Path | Akses | Status | Deskripsi |
| :--- | :--- | :--- | :---: | :--- |
| `GET` | `/chapters/{chapter_id}/pages` | Login | `200` | Daftar Page aktif dalam Chapter (`?page=1&size=20`). |
| `POST` | `/chapters/{chapter_id}/pages` | Pemilik | `201` | Menambahkan Page baru (`title`, `description` opsional) di posisi terakhir Chapter. |
| `GET` | `/pages/{page_id}` | Login | `200` | Detail satu Page; mendukung `?include=objects` untuk menyertakan daftar blok Markdown. |
| `PATCH` | `/pages/{page_id}` | Pemilik | `200` | Mengubah `title` dan/atau `description` Page. |
| `DELETE` | `/pages/{page_id}` | Pemilik | `204` | Soft delete Page beserta seluruh Object di dalamnya. |
| `PUT` | `/chapters/{chapter_id}/pages/reorder` | Pemilik | `204` | Mengurutkan ulang seluruh Page aktif dalam Chapter. |

#### Objects (6 Endpoint)

| Method | Path | Akses | Status | Deskripsi |
| :--- | :--- | :--- | :---: | :--- |
| `GET` | `/pages/{page_id}/objects` | Login | `200` | Daftar blok Markdown (`Object`) aktif dalam Page (`?page=1&size=20`). |
| `POST` | `/pages/{page_id}/objects` | Pemilik | `201` | Menambahkan blok Markdown (`contentMd`) baru pada Page. |
| `GET` | `/objects/{object_id}` | Login | `200` | Mengambil detail satu blok Markdown. |
| `PATCH` | `/objects/{object_id}` | Pemilik | `200` | Mengubah isi `contentMd` pada Object. |
| `DELETE` | `/objects/{object_id}` | Pemilik | `204` | Soft delete satu Object. |
| `PUT` | `/pages/{page_id}/objects/reorder` | Pemilik | `204` | Mengurutkan ulang seluruh Object aktif dalam Page. |

#### Search (1 Endpoint)

| Method | Path | Akses | Status | Deskripsi |
| :--- | :--- | :--- | :---: | :--- |
| `GET` | `/search` | Login | `200` | Pencarian Full-Text dengan query wajib `q` (minimal 2 karakter), filter opsional `type` (`book,chapter,page,object`), `bookId`, `page`, dan `size`. |

### Format Standar Error API

Seluruh error REST API dikembalikan dalam format JSON konsisten oleh `GlobalExceptionHandler`:

```json
{
  "status": 403,
  "error": {
    "code": "forbidden",
    "message": "Anda hanya dapat mengubah Book milik Anda sendiri",
    "details": []
  },
  "path": "/books/71",
  "timestamp": "2026-11-23T14:10:00+07:00"
}
```

Kode error yang digunakan: `validation_failed` (`400`), `malformed_request` (`400`), `invalid_reorder` (`400`), `unauthorized` (`401`), `forbidden` (`403`), `not_found` (`404`), `slug_conflict` (`409`), `conflict` (`409`), dan `internal_error` (`500`).

### Contoh Pengujian API Cepat

#### PowerShell (Windows)

```powershell
# 1. Login dan simpan token
$auth = Invoke-RestMethod -Method Post `
  -Uri "http://localhost:8080/auth/login" `
  -ContentType "application/json" `
  -Body '{"email":"arman@nodus.local","password":"kmzwa8awa"}'

$headers = @{ Authorization = "Bearer $($auth.token)" }

# 2. Lihat profil & daftar Book
Invoke-RestMethod -Uri "http://localhost:8080/me" -Headers $headers
Invoke-RestMethod -Uri "http://localhost:8080/books?page=1&size=20" -Headers $headers

# 3. Buat Book baru
$book = Invoke-RestMethod -Method Post `
  -Uri "http://localhost:8080/books" `
  -Headers $headers `
  -ContentType "application/json" `
  -Body '{"title":"Panduan API Uji","description":"Contoh pembuatan Book"}'

# 4. Cari konten dengan Full-Text Search
Invoke-RestMethod -Uri "http://localhost:8080/search?q=Panduan&type=book,page,object" -Headers $headers

# 5. Hapus Book uji & logout
Invoke-RestMethod -Method Delete -Uri "http://localhost:8080/books/$($book.id)" -Headers $headers
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/auth/logout" -Headers $headers
```

#### cURL (Linux / macOS / Git Bash)

```bash
# 1. Login
TOKEN=$(curl -s -X POST http://localhost:8080/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"arman@nodus.local","password":"kmzwa8awa"}' | sed -n 's/.*"token":"\([^"]*\)".*/\1/p')

# 2. Ambil daftar Book
curl -s -H "Authorization: Bearer $TOKEN" "http://localhost:8080/books?page=1&size=20"

# 3. Pencarian Full-Text
curl -s -H "Authorization: Bearer $TOKEN" "http://localhost:8080/search?q=PostgreSQL"

# 4. Logout
curl -s -X POST -H "Authorization: Bearer $TOKEN" http://localhost:8080/auth/logout -i
```

---

## 5. Daftar Environment Variable

Seluruh konfigurasi sensitif dan spesifik lingkungan dapat ditimpa melalui environment variable (lihat template di [.env.example](.env.example), [docker-compose.yml](docker-compose.yml), dan [application.properties](src/main/resources/application.properties)).

| Variable | Default Lokal (`application.properties`) | Default Docker Compose (`docker-compose.yml`) | Fungsi |
| :--- | :--- | :--- | :--- |
| `APP_PORT` | `8080` | `8080` | Port host yang dipetakan ke port `8080` container `nodus-app`. |
| `POSTGRES_DB` | `nodus` | `nodus` | Nama database PostgreSQL. |
| `POSTGRES_USER` | `postgres` | `postgres` | Username koneksi PostgreSQL. |
| `POSTGRES_PASSWORD` | `postgres` | `postgres` | Password koneksi PostgreSQL. |
| `POSTGRES_PORT` | `5433` | `5433` | Port host yang dipetakan ke port `5432` container `nodus-postgres`. |
| `POSTGRES_HOST_AUTH_METHOD` | `trust` (Docker Postgres) | `trust` | Metode autentikasi host pada image `postgres:17-alpine` untuk dev lokal (ganti ke `scram-sha-256` di server bersama/produksi). |
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://localhost:5433/nodus` | `jdbc:postgresql://postgres:5432/${POSTGRES_DB}` | URL JDBC PostgreSQL yang digunakan Spring Boot. |
| `SPRING_DATASOURCE_USERNAME` | `postgres` | `${POSTGRES_USER}` | Username datasource Spring Boot. |
| `SPRING_DATASOURCE_PASSWORD` | `postgres` | `${POSTGRES_PASSWORD}` | Password datasource Spring Boot. |
| `SPRING_FLYWAY_ENABLED` | `true` | `true` | Mengaktifkan atau menonaktifkan migrasi skema Flyway saat startup. |
| `SPRING_FLYWAY_BASELINE_ON_MIGRATE` | `true` | `true` | Membuat tabel `flyway_schema_history` otomatis pada schema non-empty yang belum pernah memakai Flyway. |
| `SPRING_FLYWAY_BASELINE_VERSION` | `1` | `1` | Versi baseline awal untuk database existing agar migrasi `V2` tetap dieksekusi. |
| `SPRING_JPA_SHOW_SQL` | `true` | `false` | Menampilkan query SQL Hibernate pada log stdout. |
| `SWAGGER_UI_ENABLED` | `true` | `true` | Mengaktifkan atau menonaktifkan halaman Swagger UI (`/swagger-ui.html`). |

---

## 6. Menjalankan Aplikasi Secara Lokal

### Prasyarat

- Java Development Kit (JDK) `25`
- Docker Desktop (untuk menjalankan PostgreSQL 17) atau instalasi lokal PostgreSQL 17 pada port `5433` dengan database `nodus`
- Koneksi internet saat build pertama kali untuk mengunduh dependensi Maven

### Langkah Menjalankan

1. **Masuk ke direktori repositori dan nyalakan PostgreSQL:**

   ```powershell
   cd C:\Armen\Java\nodus
   docker compose up -d postgres
   ```

   Pastikan container `nodus-postgres` berstatus `healthy`:

   ```powershell
   docker compose ps
   ```

2. **Jalankan seluruh unit test, integration test, dan smoke test (`85` test pada `16` kelas):**

   Windows PowerShell:
   ```powershell
   .\mvnw.cmd test

   # Atau jalankan khusus 5 skenario Smoke Test backend
   .\mvnw.cmd test "-Dtest=SmokeTest"

   # Jalankan 7 skenario UI Smoke Test berbasis browser asli (Playwright, server harus aktif di port 8080)
   cd ui-tests
   npm install
   npm run smoke
   ```

   Linux / macOS:
   ```bash
   ./mvnw test

   # Atau jalankan khusus 5 skenario Smoke Test
   ./mvnw test -Dtest=SmokeTest
   ```

3. **Jalankan aplikasi secara lokal:**

   Menggunakan Maven Spring Boot plugin (dengan live reload template Thymeleaf saat pengembangan):
   ```powershell
   .\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--spring.thymeleaf.cache=false"
   ```

   Atau build executable JAR lalu jalankan:
   ```powershell
   .\mvnw.cmd package -DskipTests
   java -jar target\nodus-0.0.1-SNAPSHOT.jar
   ```

4. **Verifikasi aplikasi berjalan:**
   - Web UI: `http://localhost:8080`
   - Swagger UI: `http://localhost:8080/swagger-ui.html`
   - OpenAPI JSON: `http://localhost:8080/v3/api-docs`

---

## 7. Build dan Deployment Menggunakan Docker Compose

### Arsitektur Container

- Stage `build` pada `Dockerfile` (`eclipse-temurin:25-jdk-alpine`) menormalisasi line ending `mvnw`, mengunduh dependensi Maven di layer terpisah (`dependency:go-offline`) untuk cache build, lalu memaketkan `nodus-*.jar`.
- Stage `runtime` (`eclipse-temurin:25-jre-alpine`) hanya menyalin executable JAR ke `/app/app.jar`, menjalankannya sebagai user non-root `spring:spring`, dan memasang `HEALTHCHECK` ke `http://localhost:8080/v3/api-docs`.
- Pada `docker-compose.yml`, service `postgres` (`nodus-postgres`) memasang volume persisten `postgres_data` ke `/var/lib/postgresql/data` dengan health check `pg_isready`, sedangkan service `app` (`nodus-app`) menunggu `postgres` berstatus `service_healthy` sebelum start dan terhubung lewat `jdbc:postgresql://postgres:5432/nodus`.

### Langkah Build dan Jalankan Stack

1. **(Opsional) Buat file `.env` jika ingin mengubah port atau kredensial:**

   ```powershell
   Copy-Item .env.example .env
   ```

2. **Validasi konfigurasi dan build image Docker:**

   ```powershell
   docker compose config --quiet
   docker compose build
   ```

3. **Jalankan stack di background:**

   ```powershell
   docker compose up -d
   ```

4. **Periksa status health check kedua service:**

   ```powershell
   docker compose ps
   ```

   Pastikan `nodus-postgres` dan `nodus-app` keduanya berstatus `Up ... (healthy)`.

5. **Periksa eksekusi migrasi Flyway pada log dan database:**

   ```powershell
   docker compose logs app
   docker exec nodus-postgres psql -U postgres -d nodus -c "SELECT installed_rank, version, description, script, success FROM flyway_schema_history ORDER BY installed_rank;"
   ```

   Pada startup pertama di database existing, log menampilkan baseline `v1` dan eksekusi migrasi `V2` hingga `V5` (`V5__add_description_to_chapters_and_pages.sql`). Pada restart berikutnya, Flyway mencatat `Schema "public" is up to date. No migration necessary.`

6. **Uji pembuatan ulang container (verifikasi persistensi volume):**

   ```powershell
   docker compose down
   docker compose up -d
   docker compose ps
   ```

   Perintah `docker compose down` menghapus kedua container dan jaringan, tetapi mempertahankan volume `nodus_postgres_data` sehingga seluruh data tetap utuh saat container baru menyala.

7. **Menghentikan stack:**

   ```powershell
   # Matikan container, pertahankan seluruh data di volume PostgreSQL
   docker compose down

   # HANYA jika ingin menghapus total seluruh data database (tidak dapat dibatalkan)
   docker compose down -v
   ```

---

## 8. Panduan Penggunaan Aplikasi

### Akun Demo Bawaan

Saat aplikasi menyala, `DataSeeder` otomatis menyiapkan dua akun uji untuk mencoba skenario pemilik dan pembaca lintas user:

| Nama User | Email | Password |
| :--- | :--- | :--- |
| `Arman Daniswara` | `arman@nodus.local` | `kmzwa8awa` |
| `Rina Kusuma` | `rina@nodus.local` | `kmzwa8awa` |

### Menggunakan Web UI (`http://localhost:8080`)

1. Buka `http://localhost:8080`. Jika belum login, aplikasi mengarahkan ke `/login`.
2. Masukkan email dan password akun (misalnya `arman@nodus.local` / `kmzwa8awa`), lalu klik **Login**.
3. Pada halaman **Kelola Buku** (`/ui/books`), gunakan form **Tambah Buku** untuk membuat koleksi baru, lalu kelola daftar **Koleksi Aktif** (ubah inline, ubah urutan via drag-and-drop, atau hapus).
4. Klik salah satu Buku dari sidebar kiri (yang memiliki scroll independen) untuk membuka tampilan baca 3 kolom (`/ui/books/{id}`):
   - **Kolom kiri:** Navigasi **Kelola Buku**, **Pencarian Full-Text**, dan daftar seluruh **Buku** aktif.
   - **Kolom tengah:** Tampilan satu halaman utuh berisi judul & slug Buku, seluruh **Chapter**, **Page**, dan blok **Markdown** tanpa garis pemisah. Pemilik buku dapat klik langsung pada judul, deskripsi Chapter/Page, maupun blok konten untuk mengedit inline (`Enter`/`Ctrl + Enter` untuk simpan, `Esc` untuk batal), menyeret handle untuk mengubah urutan, serta berpindah antar buku melalui kartu **← Sebelumnya** dan **Selanjutnya →** di bagian bawah halaman.
   - **Kolom kanan (Daftar Isi):** Outline sticky 3 tingkat (**Chapter -> Page -> Blok**) dengan smooth scroll, scroll-spy otomatis, dan drawer pada layar tablet/mobile.
5. Gunakan kotak pencarian di tengah header (pintasan `Ctrl + K`) atau menu **Pencarian Full-Text** (`/ui/search`) untuk mencari judul dan isi Markdown dengan filter tipe entitas (`book`, `chapter`, `page`, `object`) maupun filter Buku tertentu.
6. Klik avatar profil di pojok kanan atas untuk melihat informasi akun atau klik **Keluar** untuk mencabut token sesi dan menghapus cookie browser.

### Menggunakan Swagger UI (`http://localhost:8080/swagger-ui.html`)

1. Buka `http://localhost:8080/swagger-ui.html`.
2. Buka endpoint `POST /auth/login` pada grup **Auth**, klik **Try it out**, masukkan kredensial (misalnya `arman@nodus.local` / `kmzwa8awa`), lalu klik **Execute**.
3. Salin nilai field `token` dari JSON response.
4. Klik tombol **Authorize** di kanan atas halaman Swagger, tempel nilai token pada kolom `bearerAuth` (tanpa mengetik ulang kata `Bearer`), klik **Authorize**, lalu **Close**.
5. Jalankan endpoint pada grup **Books**, **Chapters**, **Pages**, **Objects**, atau **Search**. Jika mencoba mengubah/menghapus Book milik user lain, API akan mengembalikan `403 Forbidden`.

---

## 9. Backup, Restore, dan Penanganan Masalah Dasar

### Backup Database PostgreSQL

Gunakan format custom binary (`-Fc`) agar aman dari masalah encoding shell Windows (PowerShell 5.1 secara default mengubah redireksi `>` menjadi UTF-16 LE yang gagal dibaca oleh `psql`).

**Format custom binary (disarankan untuk Windows & Linux):**

```powershell
# Buat dump di dalam container lalu salin ke host
docker exec nodus-postgres pg_dump -U postgres -d nodus -Fc -f /tmp/nodus_backup.dump
docker cp nodus-postgres:/tmp/nodus_backup.dump .\nodus_backup.dump
docker exec nodus-postgres rm -f /tmp/nodus_backup.dump
```

**Format plain SQL (Linux / macOS / Git Bash):**

```bash
docker exec nodus-postgres pg_dump -U postgres -d nodus --clean --if-exists > nodus_backup.sql
```

### Restore Database PostgreSQL

Hentikan container aplikasi terlebih dahulu agar tidak ada transaksi terbuka saat restore berlangsung:

```powershell
# 1. Hentikan service app (biarkan postgres tetap menyala)
docker compose stop app

# 2. Salin file dump ke container postgres dan jalankan pg_restore
docker cp .\nodus_backup.dump nodus-postgres:/tmp/nodus_backup.dump
docker exec nodus-postgres pg_restore -U postgres -d nodus --clean --if-exists --no-owner /tmp/nodus_backup.dump
docker exec nodus-postgres rm -f /tmp/nodus_backup.dump

# 3. Nyalakan kembali service app dan verifikasi data
docker compose start app
docker exec nodus-postgres psql -U postgres -d nodus -c "SELECT count(*) AS active_books FROM books WHERE deleted_at IS NULL;"
```

Jika file backup berupa plain SQL (`nodus_backup.sql`) pada Linux/macOS/Git Bash:

```bash
docker compose stop app
docker exec -i nodus-postgres psql -U postgres -d nodus < nodus_backup.sql
docker compose start app
```

### Penanganan Masalah Dasar (Troubleshooting)

| Gejala | Penyebab Umum | Penanganan |
| :--- | :--- | :--- |
| Port `8080` atau `5433` gagal bind (`port is already allocated`) | Server lokal (`java -jar` / IDE) atau instans Postgres lain masih memakai port tersebut. | Hentikan proses lokal yang memakai port, atau ubah `APP_PORT` / `POSTGRES_PORT` di `.env` lalu jalankan `docker compose up -d`. |
| Container `nodus-app` gagal konek ke `localhost:5433` | Menjalankan `docker run` tanpa override `SPRING_DATASOURCE_URL`. | Jalankan lewat `docker compose up -d`, atau tambahkan `-e SPRING_DATASOURCE_URL=jdbc:postgresql://host.docker.internal:5433/nodus` pada `docker run`. |
| Flyway gagal start: `Found non-empty schema(s) "public" but no schema history table` | Database lama sudah berisi tabel tetapi `SPRING_FLYWAY_BASELINE_ON_MIGRATE` dimatikan. | Pastikan `SPRING_FLYWAY_BASELINE_ON_MIGRATE=true` dan `SPRING_FLYWAY_BASELINE_VERSION=1`. |
| Semua request API / Web UI tiba-tiba `401 Unauthorized` atau diarahkan ke `/login` | Container atau proses Spring Boot baru saja restart sehingga sesi in-memory terhapus. | Login ulang melalui `POST /auth/login` atau `/login` untuk mendapatkan token baru. |
| Operasi ubah/hapus/reorder mengembalikan `403 Forbidden` | Akun yang login bukan pemilik Book tersebut. | Login sebagai pemilik Book (terlihat pada kolom `createdByName` / label pemilik di Web UI). |
| `POST /books` atau `PATCH /books/{id}` mengembalikan `409 Conflict` (`slug_conflict`) | Slug sudah dipakai oleh Book aktif lain. | Gunakan nilai `slug` berbeda atau kosongkan `slug` saat membuat Book baru agar dibentuk dari judul. |
| `./mvnw` gagal di Docker dengan error `\r: not found` | File `mvnw` ter-checkout dengan line ending CRLF di Windows. | `Dockerfile` sudah menyertakan `sed -i 's/\r$//' mvnw`; pastikan `.gitattributes` tetap menjaga `/mvnw text eol=lf`. |
| Perubahan CSS/JS Web UI tidak langsung muncul di browser | Cache browser masih menyimpan versi aset lama. | Lakukan hard refresh (`Ctrl+Shift+R`) atau naikkan query parameter versi (`?v=...`) di `src/main/resources/templates/layout.html`. |

---

## 10. Keterbatasan Implementasi dan Pekerjaan yang Belum Selesai

Daftar berikut mencatat batasan pada implementasi saat ini yang perlu diselesaikan sebelum deployment produksi:

1. `AuthService` masih membandingkan password plaintext di `users.password`. Migrasi ke BCrypt atau Argon2 perlu dilakukan beserta penyesuaian panjang validasi kolom password pada entitas `User`.
2. Token Bearer dan sesi Web UI disimpan di `ConcurrentHashMap` dalam memori JVM (`AuthService`). Restart container memutus seluruh sesi aktif dan desain ini belum mendukung deployment multi-replica tanpa shared session store seperti Redis atau tabel token di database.
3. Belum tersedia endpoint registrasi, ganti password, maupun peran administrator. Pembuatan akun baru saat ini hanya melalui `DataSeeder` atau insert SQL langsung ke tabel `users`.
4. Web UI belum memakai Spring Security penuh. Cookie `NODUS_TOKEN` sudah memakai `HttpOnly=true`, namun atribut `Secure`, `SameSite`, proteksi CSRF token pada form POST, dan terminasi HTTPS/TLS belum diaktifkan.
5. Rendering Markdown pada `Object` berjalan di sisi klien (`nodus.js`) dengan escape HTML dasar (belum menggunakan parser/sanitizer Markdown penuh seperti CommonMark server-side atau DOMPurify untuk fitur tabel kompleks dan raw HTML).
6. Operasi soft delete mengisi kolom `deleted_at`, tetapi belum ada endpoint API maupun tampilan Trash/Restore di Web UI untuk melihat atau memulihkan item terhapus.
7. `SearchService` memakai konfigurasi `to_tsvector('simple', ...)`, sehingga belum mendukung stemming bahasa Indonesia/Inggris atau toleransi salah ketik (`pg_trgm`), serta kolom `description` pada `Chapter` dan `Page` belum ikut diindeks FTS.
8. Kolom `users.name` dibatasi `VARCHAR(20)` di skema database dan validasi entitas, sehingga nama lengkap yang lebih panjang akan ditolak.
9. Sidebar Web UI memuat hingga 100 Book pertama tanpa pagination/virtual scroll apabila jumlah Book melebihi batas tersebut.
10. Belum tersedia Spring Boot Actuator/Prometheus metrics, workflow CI/CD otomatis, maupun pengukuran Lighthouse dan Core Web Vitals.
