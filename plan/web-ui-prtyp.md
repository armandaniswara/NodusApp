# Plan: Web UI Terpadu di Proyek Nodus (Thymeleaf + HTMX)

**Arsitektur Terpadu (Satu Proyek Spring Boot):**
```text
Browser  --HTML-->  Web controller (Thymeleaf) --\
                                                   +--> Service --> Repository --> DB
Klien API --JSON--> REST controller (JSON)       --/
```
Semua aturan bisnis (`slug`, `position`, soft delete berantai, validasi, pencarian Full-Text, autentikasi) tetap berada di lapisan `service` sehingga tidak ada duplikasi logika antara `web/` dan REST API.

---

## 1. Struktur Paket & Resource (Di Dalam `C:\Armen\Java\nodus`)

- `src/main/java/com/example/nodus/controller/` : `@RestController` & DTO untuk REST API JSON (28 endpoint)
- `src/main/java/com/example/nodus/web/` : `@Controller` Thymeleaf (`WebUiController`, `@Hidden` dari OpenAPI)
- `src/main/java/com/example/nodus/service/` : Lapisan service bersama (`AuthService`, `BookService`, `ChapterService`, `PageService`, `ObjectService`, `SearchService`)
- `src/main/java/com/example/nodus/repository/` : Spring Data JPA repository
- `src/main/java/com/example/nodus/entity/` : Entity JPA (`User`, `Book`, `Chapter`, `Page`, `Object`)
- `src/main/resources/templates/` : `layout.html`, `login.html`, `books/`, `chapters/`, `pages/`, `search/`
- `src/main/resources/static/` : `css/nodus.css`, `js/nodus.js`

---

## 2. Design Read, Dials, & Alasan Keputusan (Antislop R-31)

- **Design Read**:
  > Reading this as: ruang baca dan penulisan dokumentasi hierarkis (Book > Chapter > Page > Object Markdown) untuk engineer dan penulis teknis, dengan gaya editorial kertas hangat (Warm Paper & Ink), dial **ENERGY 1 / RHYTHM 2 / MOTION 1**.

- **Alasan Satu Baris (R-31)**:
  1. **Layout (R-05, C-3)**: Struktur workspace buku dengan sidebar navigasi koleksi Book di sisi kiri dan area kerja detail/konten di panel utama, fokus pada hierarki dokumen tanpa stat card atau chart rekayasa.
  2. **Palet Warna (R-01, R-25, R-29)**: Kertas hangat `#FAF7F2` & panel `#F0ECE1` dengan tinta `#1C1917` (16.37:1) dan 1 aksen terracotta `#9A3412` (7.31:1 dengan `#FFFFFF`) agar nyaman dibaca lama.
  3. **Tema Terang & Gelap (R-21, R-34)**: Toggle tema fungsional dengan mode gelap `#141413`, `#1F1E1D`, teks `#F5F5F4` (16.90:1), dan aksen `#F59E0B` (8.58:1 dengan `#141413`).
  4. **Tipografi (R-06)**: Serif untuk judul Book/Chapter/Page, sans-serif bersih untuk kontrol UI, dan monospace hanya pada textarea/blok kode Markdown.
  5. **Motif Identitas**: Penomoran posisi dua digit (`01`, `02`, `03`) dari field `position` database.
  6. **Aset Visual (R-23, R-38)**: Wordmark teks **Nodus**, inisial user aktif dari `AuthService`, tanpa testimoni/statistik palsu.

---

## 3. Rincian Route Web UI (`WebUiController`)

- `GET /`, `GET /login`, `POST /login`, `POST /ui/logout`: Sesi token via HTTP-only cookie `NODUS_TOKEN` (mendukung pengisian cepat akun dummy `Arman Daniswara` / `kmzwa8awa`).
- `GET /ui/books`, `POST /ui/books`, `GET /ui/books/{bookId}`, `POST /ui/books/{bookId}/update`, `POST /ui/books/{bookId}/delete`, `POST /ui/books/{bookId}/move`
- `POST /ui/books/{bookId}/chapters`, `GET /ui/chapters/{chapterId}`, `POST /ui/chapters/{chapterId}/update`, `POST /ui/chapters/{chapterId}/delete`, `POST /ui/books/{bookId}/chapters/{chapterId}/move`
- `POST /ui/chapters/{chapterId}/pages`, `GET /ui/pages/{pageId}`, `POST /ui/pages/{pageId}/update`, `POST /ui/pages/{pageId}/delete`, `POST /ui/chapters/{chapterId}/pages/{pageId}/move`
- `POST /ui/pages/{pageId}/objects`, `POST /ui/pages/{pageId}/objects/{objectId}/update`, `POST /ui/pages/{pageId}/objects/{objectId}/delete`, `POST /ui/pages/{pageId}/objects/{objectId}/move`
- `GET /ui/search` (mendukung partial fragment saat header `HX-Request: true` dikirim untuk live search).
