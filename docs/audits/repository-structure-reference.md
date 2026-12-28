# Referensi Struktur Repository dan Penamaan

Dokumen ini mencatat struktur aktual repository **ZiroLogistics-Backend** pada saat audit dan pola yang dapat dijadikan referensi untuk proyek lain, termasuk NUN Adventure. Dokumen ini bersifat dokumentasi; tidak mengubah source code, konfigurasi build, maupun aturan bisnis WMS.

## Snapshot audit

- Repository: `Youuzzi/ZiroLogistics-Backend`
- Branch yang diperiksa: `main`
- Commit acuan: `bee95bca6fb90419b0594e3071cf5315a7ffcade`
- Jumlah entri Git tree: 804
- File Java production: 231
- File Java test: 171
- Build system: Maven
- Status tree: lengkap, tidak terpotong oleh GitHub API.

## Struktur tingkat atas

```text
ZiroLogistics-Backend/
├── .docker/
├── .github/
│   └── workflows/
├── .mvn/
├── docs/
│   ├── api/
│   ├── architecture/
│   ├── audits/
│   ├── database/
│   ├── deployment/
│   ├── project/
│   ├── roadmap/
│   ├── runtime/
│   ├── security/
│   ├── testing/
│   └── wms/
├── qa/
│   └── test-plans/
├── src/
│   ├── main/
│   │   └── java/
│   │       └── com/zirocraft/zirologistics/wms/
│   └── test/
│       └── java/
│           └── com/zirocraft/zirologistics/wms/
├── tests/
│   └── performance/
├── compose.yml
└── pom.xml
```

## Pola source backend

Source dikelompokkan berdasarkan domain terlebih dahulu. Di dalam domain, subfolder menunjukkan lapisan atau tanggung jawab teknis.

Contoh struktur aktual (representatif, bukan daftar seluruh file):

```text
src/main/java/com/zirocraft/zirologistics/wms/
├── adjustment/
│   ├── application/
│   └── http/
├── authorization/
│   ├── application/
│   ├── domain/
│   ├── http/
│   └── infrastructure/
│       └── persistence/
├── bootstrap/
├── governance/
│   └── domain/
├── identity/
│   ├── application/
│   ├── domain/
│   ├── http/
│   └── infrastructure/
│       ├── config/
│       ├── delivery/
│       └── persistence/
├── inbound/
│   ├── application/
│   └── http/
├── inventory/
│   ├── application/
│   └── http/
├── outbound/
│   ├── application/
│   └── http/
├── platform/
│   ├── authorization/
│   ├── identity/
│   ├── support/
│   └── tenancy/
├── replenishment/
│   ├── application/
│   └── http/
├── reporting/
│   ├── application/
│   └── http/
├── security/
│   ├── authentication/
│   ├── config/
│   ├── mfa/
│   └── throttling/
├── tenancy/
│   ├── application/
│   ├── domain/
│   ├── http/
│   └── infrastructure/
└── warehouse/
    ├── application/
    └── http/
```

### Makna lapisan yang terlihat

| Folder | Pemakaian yang terlihat |
|---|---|
| Domain (misalnya `identity/`, `inventory/`) | Batas kapabilitas bisnis |
| `application/` | Use case, service aplikasi, orchestration |
| `domain/` | Policy dan model/domain behavior |
| `http/` | Controller dan batas HTTP |
| `infrastructure/` | Integrasi teknis |
| `persistence/` | Entity, repository, dan adapter penyimpanan |
| `config/` | Konfigurasi teknis |
| `delivery/` | Worker atau pengiriman pesan |

Tidak semua domain wajib memiliki seluruh lapisan tersebut. Folder dibuat sesuai kebutuhan nyata domain, bukan untuk memenuhi template kosong.

## Pola testing aktual

Testing dipisahkan dari production source melalui source root Maven yang berbeda:

```text
src/
├── main/java/com/zirocraft/zirologistics/wms/
│   ├── identity/
│   ├── inventory/
│   └── ...
└── test/java/com/zirocraft/zirologistics/wms/
    ├── identity/
    │   ├── application/
    │   ├── http/
    │   └── infrastructure/
    ├── inventory/
    │   ├── application/
    │   └── http/
    ├── security/
    └── ...
```

Pohon test mengikuti domain source sehingga test suatu domain mudah ditemukan. File test tidak dicampur ke folder production package.

### Pola akhiran nama test yang ditemukan

| Akhiran | Jumlah file | Tujuan yang tersirat dari nama |
|---|---:|---|
| `Test` | 77 | Unit atau behavior test umum |
| `IntegrationTest` | 62 | Integrasi dengan komponen/infrastruktur |
| `BoundaryTest` | 19 | Batas akses, tenant, atau security |
| `HttpTest` | 9 | Pengujian HTTP |
| `ConcurrencyTest` | 1 | Perilaku konkurensi |
| Lainnya | 3 | Nama khusus yang tidak mengikuti akhiran di atas |

Contoh nama aktual:

- `WmsMembershipAccessServiceTest.java`
- `WmsInvitationAcceptanceMySqlIntegrationTest.java`
- `WmsRoleManagementControllerHttpTest.java`
- `WmsPickingPackingTenantBoundaryTest.java`
- `WmsReplenishmentConcurrencyMySqlIntegrationTest.java`

Pola ini menunjukkan bahwa nama test menyatakan **subjek yang diuji** dan, bila relevan, **jenis pengujiannya**. Tidak semua test harus diberi kata Integration atau Http; gunakan akhiran khusus hanya jika membantu membedakan scope.

## Pola penamaan source

Contoh nama source aktual:

- `WmsInventoryAdjustmentService.java`
- `WmsRoleManagementController.java`
- `WmsEmailNormalizer.java`
- `WmsTenantPermissionPolicy.java`
- `MySqlWmsEmailOutboxStorageAdapter.java`

Karakteristik yang dapat diamati:

1. Nama class Java menggunakan PascalCase.
2. Nama umumnya menyebut konsep atau tanggung jawab utama.
3. Suffix seperti `Service`, `Controller`, `Repository`, `Entity`, dan `Adapter` menunjukkan peran teknis.
4. Nama domain/package membantu memberi konteks sehingga nama class tidak harus mengulang semua detail folder.
5. Prefix `Wms` masih banyak digunakan karena identitas dan sejarah produk WMS. Ini adalah konvensi spesifik repository ini, bukan kewajiban untuk disalin ke NUN.

## Pelajaran untuk penerapan di NUN Adventure

Ambil prinsip struktur, bukan menyalin nama WMS secara literal.

- Pertahankan pengelompokan domain dan tanggung jawab teknis yang jelas.
- Nama folder domain menjadi konteks; hindari mengulang nama domain berkali-kali pada nama file.
- Gunakan nama singkat yang menyatakan tanggung jawab, bukan rangkaian kata yang menjelaskan seluruh jalur folder.
- Hindari prefix produk seperti `Wms` atau `Nun` jika konteks package sudah jelas dan tidak ada kebutuhan teknis.
- Pisahkan test dari source production. Untuk NUN, permintaan proyek menetapkan folder `testing/` tersendiri pada backend dan frontend; ini lebih terpisah daripada konvensi Maven di repository referensi.
- Pertahankan struktur domain test yang sejajar dengan source agar test mudah ditelusuri.
- Pilih suffix test berdasarkan jenis pengujian yang benar-benar dilakukan. Jangan memberi label Integration pada unit test atau sebaliknya.
- Jangan membuat folder/lapisan kosong hanya demi keseragaman. Tambahkan hanya saat ada tanggung jawab nyata.
- Jangan memecah satu lifecycle/transaksi menjadi banyak file hanya untuk mengecilkan ukuran file.

## Batas audit

Dokumen ini merangkum struktur dan pola yang ditemukan pada Git tree commit acuan. Ini bukan penilaian bahwa setiap nama WMS sudah ideal; beberapa nama memang masih panjang dan mengandung prefix WMS. Untuk NUN, pola tersebut perlu disederhanakan sesuai konteks domain dan konvensi TypeScript/monorepo.
