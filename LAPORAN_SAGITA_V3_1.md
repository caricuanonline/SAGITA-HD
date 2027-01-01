# LAPORAN IMPLEMENTASI & ARSITEKTUR SISTEM — SAGITA V3.1

**Smart Application for Guiding Intake Therapy Adherence**  
*Copyright @ Eric Rahman Januar, S.Kep., Ners*

---

## 1. Ringkasan Proyek
- **Platform**: Android Native (Kotlin + Jetpack Compose + Material 3)
- **Application ID**: `com.aistudio.sagita.krmvpx` (`namespace = "com.example"`)
- **Backend Cloud**: Firebase Authentication (Google Sign-In via Jetpack Credential Manager) & Cloud Firestore Enterprise Edition (`ai-studio-android-sagita-4ca9f3f1-c186-4a4c-b710-572ae3d1591e`)
- **Arsitektur**: MVVM + Clean Domain Layer + Offline-First Repository (Firestore `PersistentCacheSettings` + Room `pending_writes` queue dengan `idempotency_key` & stempel waktu WIB `Asia/Jakarta`)
- **Identitas Visual**: Palet Clinical Cyan/Teal, tipografi lokal *Plus Jakarta Sans*, *Inter*, dan *JetBrains Mono*, ikon adaptif khusus SAGITA, Splash Screen V3.1, serta tata letak Login Asimetris pada tablet/PC (`>= 600.dp`).

---

## 2. 7 Koleksi Firestore Kanonis (Terkunci)
Seluruh koleksi didefinisikan konsisten 1:1 pada `firebase-blueprint.json`, `firestore.rules`, `FirestoreMappers.kt`, dan `SagitaRepository.kt`:

| No | Koleksi Kanonis | Document ID | Fungsi Klinis |
|---|---|---|---|
| 1 | `users` | `{uid}` | Akun pengguna, peran RBAC, lantai/tim, dan field opsional `legacy_pj_flag` |
| 2 | `patients` | `{patient_uid}` | Master pasien HD, BBK tervalidasi, urin residu 24 jam, lantai & tim |
| 3 | `schedules` | `{schedule_id}` | Jadwal `REGULER_2X`, `REGULER_1X`, serta `NON_REGULER` (panggilan KARU) |
| 4 | `fluid_logs` | `{log_id}` | Log asupan cairan real-time WIB ber-`idempotency_key` & antrean offline |
| 5 | `bbk_validations` | `{validation_id}` | Pengajuan & validasi Berat Badan Kering (BBK) dengan penguncian status final |
| 6 | `clinical_orders` | `{order_id}` | Instruksi klinis dokter & verifikasi Farmasi Klinis real-time |
| 7 | `audit_logs` | `{audit_id}` | Jejak audit permanen (*immutable* — `update`/`delete` ditolak di sisi server) |

---

## 3. Klasifikasi & Rumus Pembatasan Cairan (`FluidLimitCalculator.kt`)
- **REGULER_2X** (`Senin–Kamis`, `Selasa–Jumat`, `Rabu–Sabtu`):
  - Interval pendek (contoh Senin → Kamis): **pembagi 3 hari**
  - Interval akhir pekan (contoh Kamis → Senin): **pembagi 4 hari**
- **REGULER_1X** (`Senin–Senin` s.d. `Sabtu–Sabtu`): **pembagi 7 hari**
- **NON_REGULER** (panggilan KARU): **pembagi 7 hari**
- **Rumus Harian**: `round((BBK_kg × IDWG_max_% × 1000) / pembagi_hari) + urin_residu_24j_mL + penyesuaian_klinis_mL`
- **Ambang Lingkaran Indikator (`FluidProgressRing.kt`)**:
  - **Hijau (`GREEN`)**: rasio `< 0.80` (`< 80%` batas harian)
  - **Kuning (`YELLOW`)**: rasio `0.80` s.d. `1.00` (`80%–100%` batas harian)
  - **Merah (`RED`)**: rasio `> 1.00` (`> 100%` batas harian)

---

## 4. Topologi 2 Lantai & Matriks RBAC
- **Lantai 1 (`FLOOR_1`)**: 2 Perawat Primer (`PP`), **Tim A** & **Tim B** (`PA`)
- **Lantai 2 (`FLOOR_2`)**: 2 Perawat Primer (`PP`), **Tim C** & **Tim D** (`PA`)
- **7 Peran Aktif**: `SUPER_ADMIN` (kontrol penuh akun, buat/hapus pasien & petugas, pratinjau seluruh peran), `KARU`, `PP`, `PA`, `DOKTER`, `FARMASI`, `PASIEN` + dukungan opsional `legacy_pj_flag`.

---

## 5. Fitur Ekspor Laporan ZIP di Dalam Aplikasi
Melalui tab **Unit & Admin → Ekspor Laporan ZIP**, aplikasi mengekspor arsip `SAGITA_Laporan_HD_<tanggal_WIB>.zip` secara langsung menggunakan Android Storage Access Framework (tanpa izin penyimpanan luas) berisi:
1. `00_RINGKASAN_UNIT_WIB.txt`
2. `01_PASIEN_DAN_BATAS_CAIRAN.csv`
3. `02_LOG_CAIRAN_WIB.csv`
4. `03_VALIDASI_BBK.csv`
5. `04_CLINICAL_ORDERS.csv`
6. `05_JADWAL_HD.csv`
7. `06_AUDIT_LOGS_IMMUTABLE.csv`

---

## 6. Hasil Verifikasi Otomatis
- **Unit Test `FluidLimitCalculatorTest`**: LULUS (pembagi 3, 4, 7 hari serta ambang tepat 0.80 & 1.00)
- **Unit Test `SagitaZipReportExporterTest`**: LULUS (7 berkas ZIP valid & proteksi formula-injection CSV)
- **Uji Keamanan `firestore.test.js` (Emulator Lokal Port 8085)**: 7/7 LULUS & `firestore.rules` telah di-deploy ke backend Cloud Firestore
- **Kompilasi Android Gradle (`assembleDebug`)**: BUILD SUCCEEDED
