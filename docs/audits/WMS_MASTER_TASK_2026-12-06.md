# MASTER TASK: FULL WMS AUDIT, GAP REMEDIATION & SPRING FRAMEWORK SECURITY UPGRADE
## ZIROLOGISTICS WMS — LOCAL WORKSPACE

Lakukan audit menyeluruh, perbaikan root cause, security remediation, regression testing, dan dokumentasi terhadap **workspace ZiroLogistics WMS yang sedang terbuka di Codex**.

Gunakan repository dan seluruh file lokal yang tersedia di workspace saat ini.

**Jangan mengasumsikan lokasi folder, branch, commit, kondisi Git, versi source code, maupun kondisi implementasi. Periksa semuanya terlebih dahulu.**

Tugas ini menggabungkan:
1. Full Backend Audit.
2. Master Gap Identification and Remediation.
3. Stage 16 Security and Integrity Audit.
4. Spring Framework Dependabot Vulnerability Remediation.
5. Regression Testing.
6. Documentation Reconciliation.

Prioritas utama adalah kondisi backend yang benar-benar ada di workspace lokal, bukan rencana atau dokumentasi lama.

---

# 1. SUMBER KEBENARAN AUDIT

Jangan menjadikan dokumentasi yang tersedia sebagai patokan mutlak kondisi backend.

Dokumentasi mungkin belum diperbarui, sudah tidak relevan, atau tidak sesuai dengan implementasi terbaru.

Urutan sumber kebenaran:

1. Source code backend aktual di workspace lokal.
2. Database schema dan migration.
3. Test aktual beserta hasil eksekusinya.
4. Konfigurasi dan workflow yang digunakan.
5. Dokumentasi sebagai referensi dan bahan rekonsiliasi.

Jangan menganggap fitur sudah tersedia atau belum tersedia hanya berdasarkan dokumentasi.

Telusuri implementasi aktual, dependency, alur pemanggilan, database, dan test sebelum menyimpulkan status suatu fitur.

Dokumentasi tidak boleh menjadi alasan untuk mengubah implementasi yang sebenarnya sudah benar.

# 2. PEMERIKSAAN AWAL WORKSPACE

Sebelum mengubah apa pun:

- Identifikasi root project dan struktur repository.
- Periksa branch aktif dan commit yang sedang digunakan.
- Periksa status Git, termasuk staged, unstaged, dan untracked files.
- Identifikasi perubahan yang sudah dibuat pengguna.
- Periksa apakah local branch sudah sinkron dengan remote.
- Identifikasi versi Java, Maven, Spring Boot, dan dependency aktual.
- Identifikasi seluruh production source, test, migration, konfigurasi, workflow, dan dokumentasi.

Jangan menghapus, menimpa, atau mengembalikan perubahan lokal pengguna.

Jangan melakukan:
- `git reset --hard`
- `git clean`
- Force checkout.
- Penghapusan file backup.
- Penghapusan file untracked.
- Operasi destruktif lain yang berisiko menghilangkan pekerjaan pengguna.

Jangan mengubah workspace sebelum memahami kondisi awalnya.

Catat baseline:
- Root directory.
- Branch.
- Commit.
- Git status.
- Perubahan lokal yang ditemukan.
- File backup atau file lokal yang harus dipertahankan.
- Environment dan versi toolchain.

# 3. INVENTARIS DAN AUDIT MENYELURUH

Periksa seluruh file yang relevan, bukan hanya beberapa modul.

## 3.1 Production source

Audit seluruh:
- Controller.
- Service.
- Repository.
- Entity.
- DTO.
- Mapper.
- Validator.
- Security configuration.
- Authentication.
- Authorization.
- Middleware dan filter.
- Exception handler.
- Integration layer.
- Scheduler dan background jobs.
- Utility dan shared components.
- Konfigurasi aplikasi.

## 3.2 Tests

Audit seluruh:
- Unit tests.
- Integration tests.
- Security tests.
- Authentication tests.
- Authorization tests.
- Tenant isolation tests.
- API contract tests.
- Database tests.
- Workflow tests.
- Concurrency tests.
- Regression tests.

Inventaris file tidak sama dengan audit selesai.

Catat setiap file yang benar-benar telah diperiksa. Bedakan file yang hanya ditemukan dalam inventaris dengan file yang telah dianalisis implementasinya.

## 3.3 Database

Audit:
- Seluruh Flyway migrations.
- Schema dan table.
- Primary key dan foreign key.
- Unique constraints.
- Indexing.
- Check constraints.
- Relationship.
- Data ownership.
- Tenant isolation.
- Transaction boundaries.
- Locking.
- Migration ordering.
- Migration compatibility.
- Rollback dan recovery considerations.

## 3.4 Infrastructure dan delivery

Audit:
- `pom.xml`.
- Dependency management.
- Dockerfile.
- Docker Compose.
- Environment configuration.
- GitHub Actions.
- Security workflows.
- CI/CD.
- Deployment configuration.
- Secret handling.
- Dependency scanning.
- Code quality dan static analysis.

# 4. STANDAR PEMERIKSAAN

Audit seluruh aspek berikut.

## 4.1 Business logic dan workflow

- Business rules.
- Lifecycle setiap workflow.
- State transitions.
- Workflow ownership.
- Role dan permission.
- Cross-module consistency.
- Inventory movement.
- Stock reservation.
- Stock adjustment.
- Receiving dan putaway.
- Picking dan packing.
- Outbound dan shipment.
- Transfer.
- Cycle counting.
- Replenishment.
- Reporting.

Jangan mengarang business rules yang belum ditentukan.

Jika implementasi memerlukan keputusan bisnis yang tidak dapat dibuktikan dari source code atau kontrak yang sudah disepakati, catat sebagai pending decision.

## 4.2 Security

- Authentication.
- Authorization.
- Tenant isolation.
- Role-based access.
- Permission enforcement.
- Platform control plane.
- Support grants.
- MFA dan step-up authentication.
- Session management.
- JWT validation.
- Input validation.
- Injection prevention.
- Error disclosure.
- Sensitive data exposure.
- Audit logging.
- Security headers.
- Dependency vulnerabilities.

## 4.3 Integrity dan reliability

- Transaction integrity.
- Concurrency.
- Optimistic/pessimistic locking.
- Idempotency.
- Duplicate request protection.
- Data consistency.
- Race conditions.
- Cross-module integrity.
- Error handling.
- API response consistency.

## 4.4 API dan integration

- API contracts.
- HTTP status codes.
- Request validation.
- Response schemas.
- Pagination.
- Filtering.
- Sorting.
- Error envelopes.
- Correlation IDs.
- Backward compatibility.
- Integration boundaries.

# 5. STATUS DAN PRIORITAS TEMUAN

Gunakan status berikut:

- `SOLID`: implementasi dan bukti test sudah diperiksa serta memenuhi kebutuhan.
- `PARTIAL`: implementasi tersedia tetapi belum lengkap.
- `GAP`: kebutuhan belum tersedia atau belum memiliki bukti memadai.
- `FAIL`: implementasi terbukti salah, tidak konsisten, atau tidak aman.
- `NOT VERIFIED`: belum dapat dibuktikan.

Jangan memberi status `SOLID` tanpa bukti source code dan test.

Gunakan prioritas:
- `P0`: Critical security, tenant isolation breach, data corruption, atau risiko operasional sangat tinggi.
- `P1`: High security/integrity issue atau workflow utama yang salah.
- `P2`: Functional gap, reliability, atau consistency issue.
- `P3`: Improvement, maintainability, atau documentation issue.

Setiap temuan wajib memiliki:

1. Finding ID.
2. Modul.
3. File terkait.
4. Lokasi implementasi.
5. Status.
6. Prioritas.
7. Kondisi aktual.
8. Root cause.
9. Risiko atau dampak.
10. Perbaikan yang diperlukan.
11. Acceptance criteria.
12. Regression test yang diperlukan.
13. Bukti hasil validasi.

# 6. PRIORITAS P0 — SPRING FRAMEWORK DEPENDABOT SECURITY REMEDIATION

Bagian ini merupakan prioritas keamanan wajib dalam audit.

Tiga Dependabot alerts telah dilaporkan pada repository WMS.

Jangan mengabaikannya, jangan sekadar menandai sebagai known issue, dan jangan menyembunyikan vulnerability dengan dependency exclusion.

## 6.1 Vulnerability yang wajib ditangani

### Alert 1 — Spring MVC XsltView SSRF/RCE

- CVE: `CVE-2026-47884`
- Package: `org.springframework:spring-webmvc`
- Detected version: `6.2.19`
- Introduced through: `spring-boot-starter-web:3.5.16`
- Reported affected range: Spring Framework `6.2.0–6.2.19`.
- Reported risk: penggunaan `XsltView` pada kondisi mapping dan view resolution tertentu berpotensi menyebabkan SSRF dan RCE.

### Alert 2 — Spring MVC/WebFlux SSE stream corruption

- CVE: `CVE-2026-47890`
- Package: `org.springframework:spring-webmvc`
- Detected version: `6.2.19`
- Introduced through: `spring-boot-starter-web:3.5.16`
- Reported affected range: Spring Framework `6.2.0–6.2.19`.
- Reported risk: stream corruption ketika menggunakan Server-Sent Events dengan view fragments.

### Alert 3 — Spring Web reflected XSS

- CVE: `CVE-2026-59281`
- Package: `org.springframework:spring-web`
- Detected version: `6.2.19`
- Introduced through: `spring-boot-starter-web:3.5.16`
- Reported affected range: Spring Framework `6.2.0–6.2.19`.
- Reported risk: reflected XSS melalui penggunaan `Errors` dan accessor field errors tertentu ketika HTML escaping aktif.

Informasi di atas merupakan baseline alert yang dilaporkan. Verifikasi kembali CVE, affected range, patched versions, dan severity melalui advisory resmi sebelum menentukan strategi remediasi.

Jangan mengasumsikan semua vulnerability memiliki severity yang sama hanya karena label GitHub sama.

Catat perbedaan severity antara GitHub Advisory, NVD jika tersedia, dan vendor Spring.

## 6.2 Root cause investigation

Periksa:

- `pom.xml`.
- Spring Boot parent/BOM.
- Seluruh dependency management.
- Dependency tree Maven aktual.
- Dependency transitif.
- Spring Framework modules.
- Spring Security.
- Spring Web MVC.
- Spring Web.
- Spring Context.
- Spring Core.
- Spring Beans.
- Spring ORM.
- Seluruh modul Spring Framework lain yang digunakan.

Buktikan dependency path yang menyebabkan versi terdampak masuk ke aplikasi.

Jangan hanya memeriksa versi yang tertulis di `pom.xml`.

Gunakan dependency tree aktual untuk mengidentifikasi versi yang benar-benar digunakan ketika aplikasi dibangun.

## 6.3 Investigasi penggunaan fitur terdampak

Periksa apakah aplikasi menggunakan:

- `XsltView`.
- `XsltViewResolver`.
- Custom ViewResolver.
- Wildcard controller mappings.
- View name resolution.
- Server-Sent Events.
- Streaming response.
- View fragments.
- `Errors.getFieldErrors()`.
- `Errors.getFieldError()`.
- HTML escaping dan data binding terkait.

Periksa seluruh penggunaan API tersebut dalam production source dan test.

Tujuannya adalah memahami exposure aktual aplikasi.

Namun, jangan menjadikan tidak digunakannya suatu fitur sebagai alasan untuk membiarkan dependency yang sudah diketahui rentan.

Dependency tetap harus diremediasi melalui jalur versi yang didukung.

## 6.4 Strategi upgrade Spring Boot dan Spring Framework

Jangan hanya menambahkan override versi `spring-web` atau `spring-webmvc`.

Jangan mengubah versi dependency secara acak.

Spring Framework 6.2.20 dilaporkan sebagai patch melalui Enterprise Support, bukan jalur patch OSS.

Karena itu, evaluasi jalur upgrade Spring Boot/Spring Framework yang memperoleh perbaikan melalui distribusi OSS.

Target awal investigasi:

- Spring Boot 4.x.
- Spring Framework 7.x atau generasi lebih baru.
- Java 21 tetap dipertahankan.

Target kandidat yang perlu diverifikasi:

- Spring Boot `4.2.0`.
- Spring Framework `7.1.0`.

**Target kandidat bukan instruksi untuk langsung mengubah versi.**

Sebelum memilih target final:

1. Pastikan versi tersebut benar-benar tersedia dalam rilis resmi.
2. Periksa status GA, bukan hanya milestone atau snapshot.
3. Periksa status dukungan dan patch security.
4. Periksa Spring Boot BOM yang digunakan.
5. Pastikan seluruh Spring Framework modules konsisten.
6. Periksa minimum Java version.
7. Periksa kompatibilitas seluruh dependency.
8. Periksa migration guide resmi.
9. Identifikasi breaking changes.
10. Pastikan jalur upgrade tidak memindahkan aplikasi ke kombinasi dependency yang tidak didukung.

Jika Boot 4.2.0 tidak tersedia, tidak stabil, atau tidak kompatibel, cari versi Spring Boot OSS stabil yang lebih sesuai.

Jangan memaksakan versi target hanya karena tercantum dalam instruksi ini.

## 6.5 Kompatibilitas lintas modul

Evaluasi dampak upgrade terhadap:

- Spring Security.
- Spring Data JPA.
- Hibernate.
- Flyway.
- MySQL Connector.
- Jackson.
- Lombok.
- Testcontainers.
- H2.
- Spring Validation.
- Spring Mail.
- OAuth2 Resource Server.
- Seluruh dependency langsung dan transitif lainnya.

Periksa perubahan:
- Jakarta EE namespace.
- Servlet API.
- Spring Security configuration.
- Hibernate integration.
- JPA behavior.
- Jackson integration.
- Validation.
- Auto-configuration.
- Error handling.
- Testing framework.
- Configuration properties.
- Application startup.

Periksa pula Docker, CI, deployment, dan dokumentasi.

Jangan menyimpulkan kompatibilitas hanya karena Maven berhasil resolve dependency.

## 6.6 Implementasi remediasi

Jika jalur upgrade sudah terbukti kompatibel:

- Lakukan upgrade secara konsisten melalui dependency management Spring Boot.
- Pertahankan Java 21.
- Perbaiki breaking changes yang benar-benar ditemukan.
- Pertahankan business rules.
- Pertahankan API contracts.
- Pertahankan security controls.
- Pertahankan tenant isolation.
- Pertahankan error response contracts.
- Pertahankan workflow inventory.

Jangan:
- Menonaktifkan test.
- Mengurangi assertion.
- Menghapus fitur.
- Menurunkan security configuration.
- Mengubah business rules tanpa keputusan.
- Menggunakan dependency exclusion untuk menyembunyikan vulnerability.
- Memaksakan dependency override yang tidak kompatibel.
- Mengubah API contract hanya agar build berhasil.

Jika tidak ada jalur upgrade OSS yang aman dan kompatibel, dokumentasikan pilihan yang tersedia beserta dampak dan risiko. Jangan mengklaim alert selesai.

# 7. PERBAIKAN SELURUH GAP AUDIT

Setelah audit dilakukan, langsung perbaiki seluruh gap yang dapat ditentukan tanpa keputusan bisnis tambahan.

Prioritas:

1. P0 — Security, tenant isolation, data corruption, dan dependency vulnerabilities.
2. P1 — Workflow integrity, authorization, transaction, dan API contract.
3. P2 — Functional consistency, reliability, dan integration.
4. P3 — Maintainability, technical debt, dan dokumentasi.

Ketentuan:

- Perbaiki root cause.
- Tambahkan regression test.
- Periksa dampak lintas modul.
- Hindari duplikasi implementasi.
- Pertahankan perilaku yang sudah benar.
- Jangan mengubah keputusan bisnis yang belum ditentukan.
- Jangan melakukan perubahan kosmetik yang tidak berhubungan dengan temuan.
- Jangan menganggap perubahan source selesai tanpa validasi.

Kerjakan bertahap dan paralel jika aman.

Jangan melakukan perubahan paralel yang menyentuh file, dependency, migration, atau kontrak yang sama tanpa koordinasi.

# 8. REGRESSION TEST DAN VALIDASI WAJIB

Jalankan validasi berdasarkan environment lokal yang tersedia.

## 8.1 Build dan dependency

- Maven clean verification.
- Dependency tree.
- Dependency convergence.
- Dependency vulnerability scan.
- Spring Framework module consistency.
- Application startup test.

## 8.2 Application tests

- Seluruh unit tests.
- Seluruh integration tests.
- MySQL/Testcontainers tests.
- Repository tests.
- Controller/API tests.
- Transaction tests.
- Workflow tests.
- Cross-module regression tests.

## 8.3 Security tests

- Authentication.
- Authorization.
- Tenant isolation.
- JWT validation.
- Platform control-plane.
- Support grants.
- MFA dan step-up authentication.
- Error response security.
- Access control.
- Dependency vulnerability scan.

## 8.4 Database tests

- Flyway migration validation.
- Schema consistency.
- Constraint validation.
- Index validation.
- Transaction integrity.
- Concurrency tests.
- Data integrity.

## 8.5 Spring upgrade regression tests

Pastikan:

- Application context berhasil dimuat.
- Semua endpoint penting berjalan.
- Security filter chain tetap benar.
- Error envelope tetap konsisten.
- Correlation ID tetap tersedia.
- Authentication dan authorization tidak mengalami regression.
- Tenant isolation tetap berfungsi.
- JPA dan transaction behavior tetap benar.
- Flyway migration tetap berjalan.
- Testcontainers dan MySQL integration tests tetap berjalan.
- Tidak ada dependency Spring Framework yang tertinggal pada versi rentan.

Jangan mengklaim test lulus jika belum benar-benar dijalankan.

Jika test gagal, identifikasi root cause. Jangan menyembunyikan kegagalan dengan mengubah test secara tidak sah.

# 9. DOKUMENTASI DAN AUDIT RECONCILIATION

Perbarui dokumentasi berdasarkan kondisi backend aktual.

Wajib rekonsiliasi:

- Master gap register.
- Source audit.
- Test audit.
- Stage 16 roadmap.
- Security audit.
- Workflow capability audit.
- API contract.
- Dependency/version documentation.
- Deployment documentation.
- Architecture documentation.

Ketentuan:

1. Perbarui status gap lama yang sudah diselesaikan.
2. Koreksi gap lama yang ternyata tidak valid.
3. Catat gap baru yang ditemukan.
4. Catat file dan lokasi implementasi.
5. Catat acceptance criteria.
6. Catat regression tests.
7. Catat hasil validasi aktual.
8. Catat perubahan dependency dan security remediation.
9. Tandai dokumentasi lama sebagai historis jika diperlukan.
10. Jangan menyatakan implementasi lengkap tanpa bukti.

Dokumentasi harus membedakan:

- Implemented.
- Tested.
- Verified.
- Partially implemented.
- Not verified.
- Pending business decision.

Perbarui versi Java, Spring Boot, Spring Framework, Spring Security, dependency management, dan catatan breaking changes berdasarkan kondisi final yang benar-benar diterapkan.

# 10. AUDIT PROGRESS TRACKING

Buat atau perbarui master audit register yang mencatat:

- Total file relevan.
- File yang sudah diperiksa.
- File yang belum diperiksa.
- File yang hanya diinventaris.
- Temuan berdasarkan prioritas.
- Temuan berdasarkan status.
- Temuan yang sudah diperbaiki.
- Temuan yang sudah diuji.
- Temuan yang sudah diverifikasi.
- Temuan yang masih terbuka.
- Temuan yang menunggu keputusan bisnis.

Gunakan status progres yang dapat dibuktikan.

Jangan menganggap audit selesai hanya karena semua file sudah masuk inventory.

Jangan menyatakan 100% audit jika masih ada file relevan yang belum diperiksa.

Bedakan persentase:
- Inventory completion.
- Source audit completion.
- Test audit completion.
- Remediation completion.
- Validation completion.
- Documentation reconciliation completion.

# 11. GIT DAN KEAMANAN WORKSPACE

Sebelum dan setelah perubahan:

- Periksa Git status.
- Periksa diff.
- Pastikan perubahan pengguna tetap aman.
- Pastikan backup lokal tidak terhapus.
- Pastikan tidak ada file rahasia yang masuk ke Git.
- Pastikan tidak ada perubahan tidak sengaja.
- Kelompokkan perubahan berdasarkan tujuan.

Jangan melakukan push, merge, membuat PR, reset, atau operasi destruktif tanpa memastikan kondisi branch dan perubahan lokal.

Jangan melakukan push atau merge tanpa instruksi.

Siapkan perubahan lokal dalam kelompok yang jelas dan mudah direview.

# 12. URUTAN PELAKSANAAN

Ikuti urutan berikut:

1. Periksa workspace dan kondisi Git.
2. Identifikasi seluruh file repository.
3. Inventaris production source, tests, migrations, konfigurasi, workflows, dan dokumentasi.
4. Audit source code dan test aktual.
5. Periksa dependency tree dan tiga Dependabot alerts.
6. Investigasi penggunaan fitur terdampak.
7. Evaluasi jalur upgrade Spring Boot/Spring Framework OSS yang aman.
8. Bandingkan hasil audit dengan dokumentasi.
9. Catat gap lama yang masih valid.
10. Catat gap baru dan temuan yang sudah tidak relevan.
11. Perbaiki P0 security dan integrity gaps.
12. Lakukan Spring Framework security remediation jika jalur upgrade sudah tervalidasi.
13. Perbaiki gap P1, P2, dan P3 yang dapat ditentukan.
14. Tambahkan regression tests.
15. Perbarui seluruh dokumentasi.
16. Jalankan validasi menyeluruh.
17. Periksa kembali Git diff dan workspace.
18. Laporkan progres dan sisa pekerjaan berdasarkan bukti.

Jangan melewati tahap audit hanya untuk langsung mengubah dependency.

# 13. FORMAT LAPORAN AKHIR

Laporkan hasil secara ringkas, faktual, dan berbasis bukti.

## A. Workspace baseline
- Root project.
- Branch dan commit.
- Git status.
- Perubahan lokal yang dipertahankan.
- Environment dan versi toolchain.

## B. Audit progress
- Total file relevan.
- File sudah diinventaris.
- File sudah diaudit.
- File belum diaudit.
- Unit test dan integration test yang diperiksa.

## C. Gap summary
- Total P0.
- Total P1.
- Total P2.
- Total P3.
- SOLID.
- PARTIAL.
- GAP.
- FAIL.
- NOT VERIFIED.

## D. Spring security remediation
Untuk setiap CVE:
- Root cause.
- Dependency path.
- Versi terdampak.
- Versi final.
- Strategi upgrade.
- File yang berubah.
- Breaking changes.
- Test yang dijalankan.
- Hasil vulnerability scan.
- Status alert: RESOLVED, OPEN, atau NOT VERIFIED.

Jangan menyatakan Dependabot alert selesai hanya berdasarkan perubahan `pom.xml`. Pastikan dependency final dan hasil scan mendukung klaim tersebut.

## E. Implemented fixes
- Finding ID.
- Root cause.
- Perbaikan.
- File terkait.
- Regression test.
- Hasil validasi.

## F. Validation
- Build.
- Unit tests.
- Integration tests.
- MySQL/Testcontainers.
- Security tests.
- Tenant isolation.
- Flyway.
- Dependency scan.
- CI-equivalent checks.

Tampilkan jumlah test yang berhasil, gagal, dan dilewati jika tersedia.

## G. Documentation
- Dokumen diperbarui.
- Gap register.
- Stage 16 tracker.
- Dependency/security documentation.
- Status rekonsiliasi.

## H. Remaining work
- Gap yang belum selesai.
- Root cause.
- Risiko.
- Acceptance criteria.
- Pending business decisions.
- Test atau bukti yang masih diperlukan.

## I. Git state
- File modified.
- File added.
- File deleted.
- Diff summary.
- Commit dan branch.
- Konfirmasi bahwa tidak ada push atau merge tanpa instruksi.

---

# 14. ATURAN MUTLAK

- Workspace lokal adalah target kerja.
- Jangan mengasumsikan source code berdasarkan repository remote.
- Jangan menganggap dokumentasi sebagai bukti implementasi.
- Jangan mengarang hasil test.
- Jangan mengarang hasil security scan.
- Jangan mengklaim vulnerability sudah diperbaiki tanpa bukti.
- Jangan mengubah business rules yang belum ditentukan.
- Jangan menghapus perubahan pengguna.
- Jangan melakukan operasi Git destruktif.
- Jangan menurunkan security untuk membuat test lulus.
- Jangan menutup gap tanpa acceptance criteria dan bukti.
- Jangan berhenti hanya setelah membuat laporan audit.
- Perbaiki semua gap yang dapat ditentukan secara teknis dan aman.
- Jika pekerjaan terlalu besar untuk satu sesi, pertahankan audit register dan lanjutkan berdasarkan status terakhir tanpa mengulang atau menghilangkan temuan.

**PRIORITAS UTAMA: AUDIT KONDISI BACKEND YANG BENAR-BENAR ADA DI WORKSPACE LOKAL, SELESAIKAN SECURITY DAN INTEGRITY GAPS, REMEDIASI KETIGA SPRING FRAMEWORK VULNERABILITIES, DAN BUKTIKAN SEMUA PERBAIKAN DENGAN TEST SERTA VALIDASI AKTUAL.**
