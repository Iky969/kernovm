# Kepatuhan Lisensi — KernoVM

**Tanggal verifikasi:** 2026-12-03  
**Metode:** review `LICENSE`, `NOTICE`, `THIRD_PARTY_LICENSES.md`, `README`, `metadata.json`, `gradle/libs.versions.toml`, `app/build.gradle.kts`, source, fonts; `M1ComplianceAndHygieneE2ETest` (f4_*); build `assembleRelease`; `unzip -l` APK; `apksigner`; `lintVitalRelease`.  

## Kesimpulan singkat

**Ya, sudah patuh**, dengan catatan kejujuran di bawah. Aplikasi **Apache-2.0**, third-party **MIT/Apache-2.0/OFL-1.1/EPL-1.0(test-only)**, **tidak ada GPL/copyleft**, atribusi lengkap, lisensi disertakan di repo **dan** di dalam APK (`assets/licenses/`). Kunci signing **bukan** isu lisensi & sudah dirotasi (K-1).

## Aplikasi sendiri

- `LICENSE`: **Apache License 2.0** (202 baris), `Copyright 2026 Iky969`. `NOTICE`: atribusi. Lisensi mengizinkan penggunaan, modifikasi, distribusi, sublicensi, penggabungan, penjualan **selama** menyertakan salinan license + NOTICE + mempertahankan pemberitahuan. Kami memenuhi.
- Disclaimer **"WITHOUT WARRANTY"** Apache ada. **No patent**... Apache §3 patent license + retaliation. 

## Komponen pihak ketiga

### mini-rv32ima — **MIT** (Copyright 2022 CNLohr / Charles Lohr)

- Sumber: https://github.com/cnlohr/mini-rv32ima. **Diambil inspirasi** (memory map `0x80000000`/`0x10000000`/`0x11000000`/`0x11100000`, konsep arsitektur RV32IMA). 
- `Rv32ImaCpuCore` adalah **re-implementasi Kotlin dari nol**; `DiagnosticMonitorRom` **hand-assembled** + `Rv32Assembler` kustom; **tidak menyalin kode sumber mini-rv32ima**. 
- Tetap **menyertakan copyright + izin MIT penuh** (`THIRD_PARTY_LICENSES.md` §1, `NOTICE`, `app/src/main/assets/licenses/mini-rv32ima-MIT.txt`). M1 hygiene `f4_t1...mini-rv32ima`. **Patuh.** (Catatan kejujuran: tidak dapat 100% membuktikan tidak ada port substansial; atribusi MIT disertakan untuk aman.) 

### Font — SIL Open Font License 1.1

- **JetBrains Mono** (Copyright 2020 The JetBrains Mono Project Authors), `jetbrains_mono.ttf`. Reserved name: none. 
- **IBM Plex Sans** (Copyright 2017, 2019 IBM Corp. Reserved Font Name "Plex"), `ibm_plex_sans.ttf`. 
- Kami **tidak memodifikasi** binary font, **tidak memakai** Reserved Font Name untuk modifikasi, **tidak mengganti nama** font, app name bukan nama font, **tidak menjual font sendiri**. 
- **OFL 1.1 penuh disertakan** + copyright (`THIRD_PARTY_LICENSES.md` §2, `NOTICE`, `app/src/main/assets/licenses/OFL-1.1.txt`, + `THIRD_PARTY_LICENSES.md` di APK). M1 hygiene `f4_t2...font`. **Patuh.** 

### Runtime library (di-`compile` ke APK) — **Apache-2.0**

- `androidx.*` Jetpack (Activity-Compose, Compose BOM/UI/Material3/Material Icons Core+Extended, Core KTX, Lifecycle, Navigation, **Room** runtime+ktx+compiler-KSP), **Kotlin stdlib**, **KotlinX Coroutines**, **OkHttp**. Semua **Apache-2.0**; attributions + versi `THIRD_PARTY_LICENSES.md` §3. 
- `kotlinx-coroutines-*`, `androidx.test`, `ui-test*`, `ui-tooling`, `espresso`, `robolectric`, `junit` = **test-only** tidak di-distribusi. `Robolectric` **MIT**, `JUnit4` **EPL-1.0**, `androidx.test` **Apache-2.0**, `kotlinx-coroutines-test` **Apache-2.0** (§4). 
- `dependenciesInfo` `includeInApk=false`; `androidx` `lintVitalRelease`. M1 `f4_t1_gradleDependenciesAlignWithAttributedApache2AndTestLicenses` memverifikasi artifact+versi terdokumentasi. 

### Dihapus (K-9 + kebersihan lisensi)

- `com.google.gms.google-services` / `googleServices`, `google-services.json`, `googleServices`, `Google Services`. **Firebase**, **Google AI Studio scaffolding**, **Gemini** (`MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API`, `GEMINI_API_KEY`, `.env` Gemini), `play-services-location`, `firebase`, `moshi`, `coil`, `retrofit`, `accompanist`, `camera`, `credentials`, `googleid`, `datastore`, `secrets`, `logging-interceptor`, **`androidx.appcompat`/`material`** (non-ada). **Tidak ada dependency berlisensi tidak kompatibel.** 

## Tidak ada GPL / copyleft

- M1 hygiene `f4_t2...noGpl...` scan + manual. **No GPL/LGPL/AGPL.** KSP Room compiler build-time Apache. 

## Lisensi disertakan di distribusi

- Repo root: `LICENSE`, `NOTICE`, `THIRD_PARTY_LICENSES.md`. 
- **Di dalam APK:** `app/src/main/assets/licenses/` → `LICENSE-Apache-2.0.txt`, `NOTICE.txt`, `THIRD_PARTY_LICENSES.md`, `OFL-1.1.txt`, `mini-rv32ima-MIT.txt`. (`unzip -l` APK memverifikasi.) 

## Catatan kejujuran / residual

1. **Klaim tidak lebih kuat dari bukti.** Lisensi pihak ketiga diasumsikan sebagaimana dinyatakan upstream (`Apache-2.0`, `MIT`, `OFL-1.1`); kami **tidak** mengunduh/memverifikasi teks lisensi upstream online di sini, kami **menyertakan** teks lisensi resmi di repo. Kami **tidak** mengklaim memiliki hak atas kode pihak ketiga. 
2. **mini-rv32ima** hanya "inspirasi" + re-implementasi; MIT disertakan. Tidak dapat 100% menjamin tidak ada port substansial; atribusi menutupi. 
3. **`metadata.json`** K-9 `majorCapabilities=[]`, tidak ada klaim Gemini. `AboutDialog` honest. 
4. Lisensi **kunci signing** bukan lisensi kode; kunci **dirotasi & tidak di-commit** (K-1). 
5. **`app/schemas`** Room generated dipertahankan; tidak berlisensi terpisah. 

## Referensi

`LICENSE`, `NOTICE`, `THIRD_PARTY_LICENSES.md`, `app/src/main/assets/licenses/`, `docs/RELEASE_SIGNING.md`, `metadata.json`, `AUDIT.md` Bagian 4 (K-1,K-9,K-11) & Bagian 10. 
