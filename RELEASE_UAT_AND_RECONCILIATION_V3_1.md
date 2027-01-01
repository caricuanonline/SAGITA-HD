# SAGITA V3.1 — Release Hygiene, Offline Verification, RBAC UAT, ZIP Audit & FlutterFlow Reconciliation

**Aplikasi**: SAGITA (*Smart Application for Guiding Intake Therapy Adherence*) V3.1  
**Atribusi**: Copyright @ Eric Rahman Januar, S.Kep., Ners  
**Application ID (Terkunci)**: `com.aistudio.sagita.krmvpx` (`namespace = "com.example"`)  
**Firebase Project**: `gen-lang-client-0160231518`  
**Named Firestore DB**: `ai-studio-android-sagita-4ca9f3f1-c186-4a4c-b710-572ae3d1591e`

---

## 1. Release Hygiene, R8/ProGuard & Jalur Signing UAT/RC vs Produksi

### A. Audit Keselarasan Build, Manifest & Google Services
| Komponen | Lokasi | Status Audit |
|---|---|---|
| `applicationId` vs `google-services.json` | `app/build.gradle.kts`, `app/google-services.json` | **Selaras** (`com.aistudio.sagita.krmvpx`) |
| `namespace` | `app/build.gradle.kts` | **Selaras** (`com.example`, direktori R & source tetap utuh) |
| Permissions (Least Privilege) | `app/src/main/AndroidManifest.xml` | Hanya `INTERNET` & `ACCESS_NETWORK_STATE` (tanpa broad storage permission; ekspor ZIP memakai SAF) |
| Clinical Backup Hygiene | `res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml` | **Diperketat**: `sagita_offline_queue.db` (+ `-shm`/`-wal`), `firestore` cache, dan `sharedpref` dikecualikan dari cloud backup & device transfer |
| R8/ProGuard Rules | `app/proguard-rules.pro` | **Dihardening**: keep rules untuk `com.example.domain.model.**`, Room `com.example.data.local.**`, Firebase Firestore/Auth, Credential Manager, Coroutines, serta `-keepattributes SourceFile,LineNumberTable,Signature,*Annotation*` |
| Deprecation Cleanup | `SagitaAppShell.kt` | `TopAppBarDefaults.centerAlignedTopAppBarColors` diganti ke `TopAppBarDefaults.topAppBarColors` |

### B. Jalur Signing Terpisah (UAT/RC vs Produksi) Tanpa Menimpa Keystore Produksi
`app/build.gradle.kts` sudah mengeksternalisasi `signingConfigs.release` melalui environment variable (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) tanpa mengubah blok `signingConfigs` atau menambah product flavor:

1. **Jalur UAT / Release Candidate (RC)**:
   - Buat keystore UAT terpisah di luar repositori (mis. `~/keystores/sagita-uat-rc.jks`, alias `upload`) dan **jangan pernah commit `.jks` ke Git**.
   - Daftarkan SHA-1 & SHA-256 keystore UAT/RC di Firebase Console (`Android App: com.aistudio.sagita.krmvpx`) agar Google Sign-In (`CredentialManager`) berjalan pada build UAT/RC.
   - Jalankan build UAT/RC:
     ```bash
     export KEYSTORE_PATH="$HOME/keystores/sagita-uat-rc.jks"
     export STORE_PASSWORD="<UAT_STORE_PASS>"
     export KEY_PASSWORD="<UAT_KEY_PASS>"
     ./gradlew :app:assembleRelease :app:bundleRelease
     ```
2. **Jalur Produksi (Google Play / Unit HD Rumah Sakit)**:
   - Simpan keystore produksi (`sagita-prod-upload.jks`) hanya di Secret Manager / CI vault terlindungi dengan akses terbatas.
   - Gunakan `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD` produksi pada runner CI terpisah saat rilis final AAB.

### C. Pengarsipan R8 Mapping per Versi & Checklist `assembleRelease` / AAB
Saat R8 (`isMinifyEnabled = true` pada pipeline rilis CI atau verifikasi minify), arsipkan `mapping.txt` per `versionCode` + `versionName`:
```bash
VERSION_TAG="v3.1.0-vc1"
mkdir -p "release_artifacts/${VERSION_TAG}"
cp app/build/outputs/mapping/release/mapping.txt "release_artifacts/${VERSION_TAG}/mapping-${VERSION_TAG}.txt"
cp app/build/outputs/bundle/release/app-release.aab "release_artifacts/${VERSION_TAG}/sagita-${VERSION_TAG}.aab"
shasum -a 256 "release_artifacts/${VERSION_TAG}/"* > "release_artifacts/${VERSION_TAG}/SHA256SUMS.txt"
```

**Checklist Pra-Rilis APK/AAB**:
- [ ] `applicationId` tetap `com.aistudio.sagita.krmvpx`, `namespace` tetap `com.example`.
- [ ] SHA-1 keystore target (UAT/RC atau Produksi) sudah terdaftar pada OAuth Android Client di Firebase Console.
- [ ] `firestore.rules` sudah lulus seluruh test emulator dan di-deploy ke named DB `ai-studio-android-sagita-4ca9f3f1-c186-4a4c-b710-572ae3d1591e`.
- [ ] `./gradlew :app:testDebugUnitTest` (unit + Robolectric) lulus 100%.
- [ ] Uji instalasi AAB via `bundletool build-apks` di perangkat fisik Android & tablet (>= 600dp) memverifikasi login Google asimetris, splash V3.1, dan ekspor ZIP.
- [ ] `mapping.txt` diunggah ke Google Play Console / arsip rilis internal.

---

## 2. Verifikasi Offline Queue, Idempotency & Konsistensi WIB

Diimplementasikan dan diverifikasi melalui Robolectric suite `PendingWriteOfflineQueueTest.kt` (`@Config(sdk = [36])`):
- **Room `pending_writes` (`PendingWriteDao`)**:
  - Setiap mutasi klinis (`fluid_logs`, `bbk_validations`, `clinical_orders`, `schedules`, `patients`, `users`) ditulis lokal dengan status `QUEUED` sebelum disinkronkan ke Firestore `PersistentCacheSettings`.
  - **Deduplikasi `idempotency_key`**: `@PrimaryKey val idempotencyKey: String` + `OnConflictStrategy.REPLACE` di Room dan `document(idempotencyKey).set(payload)` di Firestore memastikan retry saat jaringan putus-sambung tidak menggandakan log cairan/validasi BBK.
  - **Siklus Putus-Sambung**: Diverifikasi transisi `QUEUED` → `FAILED` (error tersimpan) → retry `QUEUED` → `SYNCED` (antrean tertunda kembali ke `0`), serta `pruneSyncedBefore()` yang hanya membersihkan baris `SYNCED` lama dan tetap mempertahankan baris `QUEUED`.
- **Stempel Waktu WIB (`Asia/Jakarta`, UTC+7)**:
  - `WibTimeUtils` diverifikasi pada batas pergantian hari (`2026-12-28 17:30 UTC` = `2026-12-29 00:30 WIB`), sehingga reset harian asupan cairan seragam di semua perangkat walaupun zona waktu sistem berbeda.
- **Konsistensi Batas Cairan Lintas 7 Peran**:
  - `SagitaUiState.evaluationFor(patient)` memanggil `FluidLimitCalculator.evaluatePatient(...)` tanpa percabangan peran; diuji identik untuk seluruh 7 peran (`SUPER_ADMIN`, `KARU`, `PP`, `PA`, `DOKTER`, `FARMASI`, `PASIEN`).

---

## 3. Matriks RBAC & UAT Lintas Perangkat (Positif & Negatif)

### A. Penguatan `firestore.rules` (Anti Cross-Floor / Cross-Team & KARU-Only Non-Reguler)
- Menambahkan helper `isOnPatientCareTeam(patientUid)` pada `firestore.rules`.
- **Isolasi Lantai/Tim**: `PP` dan `PA` dari `FLOOR_2 / TIM_C` ditolak membaca maupun menulis (`fluid_logs`, `bbk_validations`, `schedules`, `clinical_orders`) pada pasien `FLOOR_1 / TIM_A` di luar `care_team_uids`.
- **Otoritas `NON_REGULER` KARU**: Pembuatan jadwal `NON_REGULER` / `status == 'CALLED_BY_KARU'` kini terkunci hanya untuk `KARU` dan `SUPER_ADMIN` (`PP`, `PA`, `PASIEN` ditolak di server).

### B. Skenario UAT Lintas Perangkat (HP Pasien/PA + Tablet PP/KARU/Dokter/Farmasi)
| ID Uji | Peran & Perangkat | Skenario | Ekspektasi Server & UI | Teruji Otomatis |
|---|---|---|---|---|
| UAT-NEG-01 | `PP` Lantai 2 / `PA` Tim C | Akses `get`/`create` pasien, `fluid_logs`, `bbk_validations`, `schedules` pasien Lantai 1 Tim A | **DITOLAK** (`PERMISSION_DENIED`) | `firestore.test.js` |
| UAT-NEG-02 | `PA` / `PASIEN` | Self-promote `role` ke `KARU`/`SUPER_ADMIN` atau aktifkan `legacy_pj_flag = true` pada diri sendiri | **DITOLAK** (`PERMISSION_DENIED`) | `firestore.test.js` |
| UAT-NEG-03 | `SUPER_ADMIN` & `PA` | `update`/`delete` dokumen `audit_logs`, atau spoofing `actor_uid` saat `create` | **DITOLAK** (strictly immutable) | `firestore.test.js` |
| UAT-POS-04 | `KARU` (Tablet) | Memicu panggilan HD `NON_REGULER` (`day_pair: ON_CALL`, `status: CALLED_BY_KARU`) | **BERHASIL**; `schedules` & `audit_logs` tercatat; pembagi cairan `/7`; `PP`/`PA` ditolak melakukan ini | `firestore.test.js` + `FluidLimitCalculatorTest` |
| UAT-POS-05 | `PA` (HP) → `PP` (Tablet) | `PA` ajukan BBK `PENDING` → `PP` validasi final menjadi `VALIDATED` → `KARU`/`PP` coba ubah ulang | Pengajuan & validasi **BERHASIL**; ubah ulang **DITOLAK** (terminal lock); hanya `SUPER_ADMIN` boleh override | `firestore.test.js` |
| UAT-POS-06 | `DOKTER` → `FARMASI` | `DOKTER` buat `clinical_orders` → `FARMASI` verifikasi (`PHARMACY_VERIFIED`) | **BERHASIL** & sinkron real-time ke seluruh dashboard | `firestore.test.js` |
| UAT-POS-07 | `PASIEN` (HP, Airplane Mode) | Input +200 mL saat offline lalu aktifkan Wi-Fi kembali | Tersimpan di Room `pending_writes` (`QUEUED`) → tersinkron sekali (`SYNCED`) tanpa duplikasi | `PendingWriteOfflineQueueTest` |

---

## 4. Audit Ekspor ZIP & Pemisahan Dataset UAT vs Instrumen Evaluasi Tesis ADDIE

### A. Keutuhan 7 Berkas Kanonis dalam `SAGITA_Laporan_HD_<tanggal_WIB>.zip`
1. `00_RINGKASAN_UNIT_WIB.txt` — Atribusi V3.1, waktu ekspor WIB, lingkup dataset, distribusi zona (Hijau/Kuning/Merah), jumlah dokumen 7 koleksi kanonis, status antrean offline.
2. `01_PASIEN_DAN_BATAS_CAIRAN.csv` — Master pasien, topologi lantai/tim, jadwal, pembagi (3/4/7), BBK, batas harian, asupan hari ini, persentase, zona.
3. `02_LOG_CAIRAN_WIB.csv` — Log asupan dengan `idempotency_key`, `recorded_at_wib`, `pending_offline`.
4. `03_VALIDASI_BBK.csv` — Riwayat pengukuran & validasi BBK final.
5. `04_CLINICAL_ORDERS.csv` — Instruksi dokter & verifikasi farmasi klinis.
6. `05_JADWAL_HD.csv` — Jadwal `REGULER_2X`, `REGULER_1X`, dan `NON_REGULER` (`CALLED_BY_KARU`).
7. `06_AUDIT_LOGS_IMMUTABLE.csv` — Jejak audit permanen seluruh aksi kritis/destruktif.

### B. Proteksi Formula-Injection CSV (OWASP)
`SagitaZipReportExporter.escapeCsv()` mensterilkan seluruh karakter pemicu formula spreadsheet (`=`, `+`, `-`, `@`, `\t`), termasuk upaya bypass spasi awal (` =EVASION()`), meratakan `\r`/`\n`, dan menerapkan kutipan ganda RFC 4180. Diverifikasi penuh pada `SagitaZipReportExporterTest`.

### C. Protokol Pemisahan Dataset UAT vs Instrumen Evaluasi Tesis ADDIE
Menggunakan `ReportDatasetScope` pada `SagitaZipReportExporter`:
- **`PRODUCTION_CLINICAL`** → `SAGITA_Laporan_HD_<tanggal_WIB>.zip` (operasional klinis unit HD).
- **`UAT_SIMULATION`** → `SAGITA_Laporan_HD_<tanggal_WIB>_UAT.zip` + stempel peringatan keras di `00_RINGKASAN_UNIT_WIB.txt`: *"DATASET UAT/SIMULASI — DILARANG DICAMPUR DENGAN INSTRUMEN EVALUASI TESIS ADDIE"*.
- **`ADDIE_THESIS_EVALUATION`** → `SAGITA_Laporan_HD_<tanggal_WIB>_ADDIE_TESIS.zip`:
  - **Anonimisasi PII otomatis** pada `01_PASIEN_DAN_BATAS_CAIRAN.csv` (`mrn` → `ANON-RM-001`, `full_name` → `Responden HD #001`) sambil mempertahankan variabel evaluasi klinis (`schedule_type`, `interval_days`, `daily_limit_ml`, `consumed_today_ml`, `percent`, `zone`).
  - Wajib dijalankan hanya terhadap data responden penelitian dengan informed consent (bukan dokumen `pt_floor*_01` hasil seed UAT).

---

## 5. Rekonsiliasi FlutterFlow terhadap Skema Firestore SAGITA V3.1

Jika masih terdapat proyek/layar pendamping atau Cloud Function lama dari **FlutterFlow**, berikut titik risiko *schema drift* dan *overwrite* yang diaudit serta mitigasinya:

| Area Risiko FlutterFlow | Perilaku Default FlutterFlow | Kontrak Terkunci SAGITA V3.1 Native | Status & Mitigasi |
|---|---|---|---|
| **Target Database Firestore** | Default selalu menulis ke `(default)` | Named DB `ai-studio-android-sagita-4ca9f3f1-c186-4a4c-b710-572ae3d1591e` | **Terisolasi**: FlutterFlow lama tidak akan diam-diam merusak DB V3.1 kecuali dikonfigurasi manual ke named DB ini. Jika dihubungkan, wajib pakai named DB yang sama. |
| **Auto-Fields pada `users`** | Menambahkan `created_time`, `photo_url`, `phone_number` secara otomatis saat Auth create | Hanya 13 key `snake_case` kanonis (`uid`, `email`, `display_name`, `role`, `floor`, `team`, `active`, `manager_uids`, `legacy_pj_flag`, `nip_or_mrn`, `created_by_uid`, `created_at`, `updated_at`) | **Diblokir server** oleh `hasOnly(...)` di `firestore.rules` (teruji di `firestore.test.js`). Matikan *Create User Document* bawaan FlutterFlow jika masih aktif. |
| **Penamaan camelCase** | Sering menghasilkan `patientId`, `totalFluidMl`, `bbkKg`, `createdAt`, `updatedAt` | 100% `snake_case` (`patient_uid`, `volume_ml`, `bbk_kg`, `created_at`, `updated_at`) | **Diblokir server** oleh `hasOnly(...)` + `hasAll(...)` di 7 koleksi. |
| **Tipe Relasi `DocumentReference`** | FlutterFlow memakai `DocumentReference` (`/patients/xxx`) untuk relasi | String ID kanonis (`patient_uid: "xxx"`, `care_team_uids: ["uid1", ...]`) | **Diblokir server** oleh `isValidId()` & `isValidUidList()`. Semua screen/action FlutterFlow wajib menyimpan `String` UID, bukan `DocumentReference`. |
| **Overwrite `set()` Tanpa `merge`** | Action *Update/Create Document* tertentu dapat menimpa seluruh dokumen dan menghapus `created_at`, `care_team_uids`, atau `legacy_pj_flag` | `incoming().created_at == existing().created_at` dan `affectedKeys().hasOnly(...)` per peran | **Diblokir server** oleh aturan anti-update-gap di `firestore.rules`. |
| **Timestamp Klien vs Server & Zona Waktu** | `getCurrentTimestamp` memakai jam lokal perangkat tanpa jaminan WIB | `FieldValue.serverTimestamp()` (`ts <= request.time`) + `log_date_wib` & `recorded_at_wib` (`Asia/Jakarta`) | **Diblokir server** jika timestamp masa depan (`ts > request.time`); custom function FlutterFlow wajib konversi eksplisit ke UTC+7 WIB. |
| **Kompatibilitas Peran `PJ`** | Layar lama mungkin memakai `role == "PJ"` | 7 peran kanonis + field opsional `legacy_pj_flag: bool` pada `users` | Migrasikan `role: "PJ"` lama ke `role: "PP"` (atau `KARU`) dengan `legacy_pj_flag: true` agar backward-compatible tanpa melanggar enum peran V3.1. |
