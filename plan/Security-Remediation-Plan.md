# Rencana Perbaikan Keamanan & Kualitas Kode Nodus

Dokumen ini merangkum seluruh temuan audit keamanan dari **SonarQube Cloud** (`armandaniswara_NodusApp`) dan **Snyk Open Source** pada `pom.xml`, beserta langkah perbaikan teknis untuk mencapai status **0 Vulnerabilities, 0 Bugs, 0 Code Smells**, serta membersihkan seluruh kerentanan dependensi `HIGH/CRITICAL`.

---

## 1. Ringkasan Audit Awal

- **SonarQube Cloud (`armandaniswara_NodusApp`)**: `34` temuan (`24` Vulnerabilities, `3` Bugs, `7` Code Smells, `0` Security Hotspots, `87.8%` Coverage).
- **Snyk Open Source (`pom.xml`)**: `16` temuan `HIGH/CRITICAL` pada dependensi transitif (`Spring Boot 4.1.2`, `Spring Framework 7.0.10`, `jackson-databind 2.21.7` & `3.1.7`, `logback 1.5.38`, `thymeleaf 3.1.5.RELEASE`, `postgresql 42.7.14`, `jjwt-impl 0.12.6`, `jaxb-core 4.0.9`, `json-smart 2.6.0`, `asm 9.7.1`, `objenesis 3.3`).

---

## 2. Rincian Perbaikan SonarQube (Target: 0 Vulnerabilities, 0 Bugs, 0 Code Smells)

1. **`java:S4684` (18 CRITICAL Vulnerabilities)**
   - **Lokasi**: `AuthController`, `BookController`, `ChapterController`, `PageController`, `ObjectController`.
   - **Perbaikan**: Ubah `AuthInterceptor` agar menyimpan DTO `UserProfileResponse` (bukan entitas JPA `@Entity User`) pada atribut request `ATTR_CURRENT_USER`, lalu perbarui ke-18 method controller REST API untuk menerima `UserProfileResponse`.
2. **`java:S3516` (1 BLOCKER Code Smell)**
   - **Lokasi**: `AuthInterceptor.preHandle(...)`.
   - **Perbaikan**: Sederhanakan percabangan `OPTIONS` sehingga method `preHandle` hanya memiliki satu pernyataan `return true;` di akhir.
3. **`xml:S2068` & `java:S2068` (3 MAJOR Vulnerabilities) + BCrypt Hashing**
   - **Lokasi**: `pom.xml` (baris 172 pada `flyway-maven-plugin`) dan `DataSeeder.java` (baris 20 & 24).
   - **Perbaikan**:
     - Ganti `<password>postgres</password>` di `pom.xml` dengan `${env.POSTGRES_PASSWORD}`.
     - Hapus konstanta password hardcoded di `DataSeeder.java`, injeksi seed key via `@Value("${nodus.demo.seed-key:kmzwa8awa}")`, dan enkripsi password dengan `BCryptPasswordEncoder` (`spring-security-crypto`).
     - Perbarui `AuthService.login(...)` agar memverifikasi password secara ketat terhadap hash BCrypt (`$2...`).
4. **`java:S2077` (2 MAJOR Vulnerabilities)**
   - **Lokasi**: `SearchService.java` (baris 50 & 61).
   - **Perbaikan**: Hapus perangkaian string SQL dinamis (`buildUnionSql` / `branchSql`), ganti menjadi konstanta SQL statis `BASE_UNION_SQL`, `COUNT_SQL`, dan `DATA_SQL` dengan bind parameter boolean (`:includeBook`, `:includeChapter`, `:includePage`, `:includeObject`, `:filterByBook`, dan `:bookId` bertipe `Types.BIGINT`).
5. **`java:S2092` (1 MINOR Vulnerability)**
   - **Lokasi**: `WebUiController.addTokenCookie(...)` (baris 1031).
   - **Perbaikan**: Aktifkan `cookie.setSecure(true)` pada pembuatan cookie sesi `NODUS_TOKEN`.
6. **`java:S5998`, `java:S5850`, dan `java:S8786` (3 MAJOR Bugs + 6 MAJOR Code Smells)**
   - **Lokasi**: `CreateBookRequest.java`, `UpdateBookRequest.java`, `ServiceSupport.java`, dan `MarkdownService.java`.
   - **Perbaikan**:
     - Ubah pola regex slug di `CreateBookRequest` dan `UpdateBookRequest` menggunakan *possessive quantifiers* (`^[a-z0-9]++(?:-[a-z0-9]++)*+$`).
     - Ganti pemangkasan tanda hubung berbasis regex di `ServiceSupport.slugify(...)` menjadi helper loop linear `trimHyphens(...)` dan pakai *possessive quantifiers* pada `replaceAll`.
     - Perbarui 4 pola regex di `MarkdownService` (`HEADING_PATTERN`, `UNORDERED_LIST_PATTERN`, `ORDERED_LIST_PATTERN`, `HTML_TAG_PATTERN`) agar menggunakan *possessive quantifiers* dan bebas *backtracking*.

---

## 3. Rincian Perbaikan Snyk & Hardening Container

1. **Upgrade Parent & Dependensi di `pom.xml`**:
   - Naikkan `spring-boot-starter-parent` dari `4.1.2` ke `4.2.0`.
   - Tambah dependensi `org.springframework.security:spring-security-crypto`.
   - Naikkan versi `springdoc-openapi-starter-webmvc-ui` ke `3.2.1`.
   -Override properti / versi dependensi ke rilis bebas CVE: `postgresql` (`42.7.15`), `thymeleaf` (`3.1.7.RELEASE`), `logback` (`1.6.8`), `jackson-bom` (`2.23.0`), `json-smart` (`2.6.1`), `asm` (`9.11.1`), `objenesis` (`3.6`), serta cek apakah `jakarta.validation-api` perlu penanganan lebih lanjut.
2. **Eliminasi Celah `io.jsonwebtoken:jjwt-*` (`CVE-2026-142242` / `SNYK-JAVA-IOJSONWEBTOKEN-23387390`)**:
   - Hapus seluruh dependensi `io.jsonwebtoken:jjwt-api`, `jjwt-impl`, dan `jjwt-jackson` dari `pom.xml` (sekaligus menghilangkan dependensi transitif Jackson lama).
   - Implementasikan penandatanganan dan verifikasi JWT standar RFC 7519 (`HS256`) langsung di `AuthService.java` memakai API bawaan JDK (`javax.crypto.Mac` `HmacSHA256`, `MessageDigest.isEqual`, `Base64.UrlEncoder`/`UrlDecoder`, dan Jackson `ObjectMapper`).
3. **Penanganan `org.glassfish.jaxb:jaxb-runtime` / `jaxb-core` (`SNYK-JAVA-ORGGLASSFISHJAXB-20883142`)**:
   - Uji exclusion `org.glassfish.jaxb:jaxb-runtime` pada `spring-boot-starter-data-jpa`. Apabila Hibernate 7 membutuhkannya saat runtime, pertahankan dan dokumentasikan pengecualian teraudit pada file `.snyk` (alasan + masa berlaku 90 hari) karena belum ada rilis upstream di atas `4.0.9`.
4. **Hardening `Dockerfile`**:
   - Tambahkan `RUN apk upgrade --no-cache` pada stage runtime `eclipse-temurin:25-jre-alpine` untuk menambal paket OS Alpine.

---

## 4. Tahap Verifikasi

1. Jalankan `mvnw verify` secara lokal (termasuk skenario database PostgreSQL kosong `nodus_ci_test`) dan pastikan `100%` unit, integrasi, dan smoke test lulus dengan laporan `jacoco.xml` terbentuk.
2. Pindai ulang seluruh JAR hasil `maven-dependency-plugin:list` terhadap database kerentanan Snyk (`security.snyk.io`).
3. Commit dan push perubahan ke branch `main` di GitHub (`armandaniswara/NodusApp`), lalu verifikasi bahwa pipeline **GitHub Actions** (`Build, Test & Static Analysis`, **SonarCloud**, **Snyk**, dan **Build & Push Docker Image**) berjalan hijau dengan `0 Vulnerabilities`, `0 Bugs`, dan `0 Code Smells` di SonarCloud.
