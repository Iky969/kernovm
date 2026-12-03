# Laporan Audit Lengkap — `Iky969/vm` (KernoVM)

> **Tanggal audit:** 2026-12-03  
> **Repo:** https://github.com/Iky969/vm  
> **Commit audit:** `7e56cb2` (`test: cancel ViewModel scopes to stop CI flake`)  
> **Cakupan:** full repo (app Android Kotlin + Compose + Room, emulator murni Kotlin, data, VM runtime, UI, build/CI, docs, test).  
> **Metode:** review kode sumber per file; verifikasi test lokal; satu scratch JUnit sementara untuk memverifikasi bug CPU lalu dihapus. **Tidak ada perubahan kode repo** selain file laporan ini.

---

## Daftar Isi

1. [Ringkasan Eksekutif](#1-ringkasan-eksekutif)
2. [Struktur & Arsitektur](#2-struktur--arsitektur)
3. [Test Lokal](#3-test-lokal)
4. [Temuan Keamanan & Supply Chain](#4-temuan-keamanan--supply-chain)
5. [Temuan Ketepatan Emulator](#5-temuan-ketepatan-emulator)
6. [Temuan Reliability & Quality](#6-temuan-reliability--quality)
7. [Temuan Build / CI / Dependency / Docs](#7-temuan-build--ci--dependency--docs)
8. [Prioritas Perbaikan](#8-prioritas-perbaikan)
9. [Catatan Batas Audit](#9-catatan-batas-audit)
10. [Audit UI Layer (Compose)](#10-audit-ui-layer-compose--hasil-review-mendalam)

---

## 1. Ringkasan Eksekutif

**KernoVM** adalah aplikasi Android **Kotlin + Jetpack Compose + Material3 + Room**, **tanpa kode native/JNI**. Emulator **murni Kotlin**. Lisensi **Apache-2.0**; `mini-rv32ima` **MIT** (C. Lohr); font **SIL OFL 1.1**.

- **Paket**: `com.aistudio.kernovm.rkvmpq`, `namespace=com.example`, `minSdk=24`, `targetSdk=36`, `compileSdk=36`, source/target **JDK 11** (CI JDK 21; README JDK 21/17).
- **Inti VM (`emulator/`)**: `Rv32ImaCpuCore` **RV32IMA + Zicsr + Zifencei M-Mode**, `misa=0x40001101`, **tanpa MMU/PMP**; UART **8250/16550A** `@0x10000000`; **CLINT** `@0x11000000`; **SYSCON** `@0x11100000` (`0x5555` poweroff / `0x7777` reboot); **VirtIO-MMIO v2** block **`/dev/vda` `@0x10001000` RO** + **`/dev/vdb` `@0x10003000` RW**; **VirtIO-net `@0x10002000`**; **FDT v17**; **VT100/ANSI**; **DiagnosticMonitorRom** RV32IMA.
- **Data (`data/`)**: Room `kernovm_local.db` **v4**; `VmProfile`, `LocalImage`; `ArchitectureValidator`; `ImageRepository` (SAF + OkHttp + **SHA-256** + ZIP + `.tar.gz` + kuota); `StoreCatalog`; `UpdateChecker`.
- **Runtime (`vm/`)**: `VmSessionManager` (1 VM aktif); `VmForegroundService` `specialUse`, `not exported`, `PendingIntent` immutable; `FreezableVirtualClock`.
- **CI**: `.github/workflows/build-release.yml`, `testDebugUnitTest`, `assembleDebug/Release`, GitHub Release, `permissions: contents: write`.
- **Self-hygiene tests**: `M1ComplianceAndHygieneE2ETest` memindai token QEMU/x86, lisensi, dependency; **tidak memindai kunci signing atau konsistensi RV32/RV64**.

### Kesimpulan

Repo kecil, **test 203 hijau**, arsitektur bersih, unduhan `https` + **SHA-256** + zip-slip + kuota + `FdtInspector`, **tidak ada JNI**, guest **tidak punya akses host** kecuali via bug emulator. **Tapi:**

1. **Kunci signing publik + password `android` + rilis APK** (`my-upload-key.jks`, `debug.keystore`).
2. **Ketidakkonsistenan RV32IMA vs RV64** (inti RV32; schema/FDT/Store/README RV64; katalog RV64; RV32 tidak bisa diimpor). `docs/SUPPORTED_GUESTS.md` sendiri jujur.
3. **Overflow batas memori CPU** `off + width <= ramLimit` (**verified** `ArrayIndexOutOfBoundsException` bukan RISC-V trap).
4. **VirtIO-block `byteOffset + bufLen > sizeBytes`** overflow.
5. **Terminal ANSI CSI** param tidak divalidasi; `repeat(huge)`.
6. **Framebuffer** `startOffset + totalPixels*2` overflow + tanpa `runCatching`.
7. **WFI "zero-busy-spin" tidak benar** (busy-spin).
8. **Privilege/CSR** U-mode tidak lengkap vs RISC-V; tidak ada MMU/PMP.
9. **Room `fallbackToDestructiveMigration(true)` + `exportSchema=false`.**
10. **Android backup `allowBackup=true` + aturan kosong.**
11. **CI shell injection `workflow_dispatch` + aksi tidak pinned + `contents: write`.**
12. **`openBrowserUrl` tanpa scheme validation.**
13. **`metadata.json` klaim Gemini; `.env.example` Gemini; `google-services` scaffolding; tidak ada implementasi.**
14. **`catch (t: Throwable)`.**
15. **`cpuThreadCount` tidak ada threading; `cpuQuotaPercent` min `10` vs klaim `25`; `cpuThreadCount` claim `1..min(4,...)`.**
16. **`createEmptyVirtualDisk` sha256 palsu; `deleteImage` path; `UpdateChecker` body tidak bounded; `readImageBytes` readBytes.**

Untuk pemakaian pribadi boleh; **jangan publish produksi dengan kunci yang di-commit**.

---

## 2. Struktur & Arsitektur

### 2.1 Modul & file utama

```
KernoVM/
├── app/build.gradle.kts
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── gradle/libs.versions.toml
├── gradle/wrapper/...                # Gradle 9.3.1
├── my-upload-key.jks                 # COMMITTED release key (password 'android')
├── debug.keystore                    # COMMITTED debug key (password 'android')
├── .env.example                      # GEMINI_API_KEY placeholder
├── metadata.json
├── README.md / NOTICE / THIRD_PARTY_LICENSES.md / LICENSE
├── docs/ONBOARDING.md / SUPPORTED_GUESTS.md / REFERENCE_FINDINGS.md / RELEASE_SIGNING.md
├── .github/workflows/build-release.yml
└── app/src/main/java/com/example/
    ├── KernoVmApplication.kt
    ├── MainActivity.kt
    ├── data/
    │   ├── ArchitectureValidator.kt   # 521
    │   ├── Entities.kt               # VmProfile, LocalImage, DistroPreset...
    │   ├── ImageRepository.kt        # 1068
    │   ├── KernoDatabase.kt          # Room DAO + MIGRATION_3_4
    │   ├── StoreCatalog.kt
    │   ├── UpdateChecker.kt
    │   └── VmRepository.kt           # guards, quota, eject ISO
    ├── emulator/
    │   ├── Rv32ImaCpuCore.kt         # 1090  RV32IMA
    │   ├── Uart8250.kt
    │   ├── VirtioBlockDevice.kt      # 521 + Iso9660Inspector
    │   ├── VirtioNetDevice.kt        # 522
    │   ├── GuestMemoryBus.kt
    │   ├── DeviceTreeBuilder.kt      # 618 + FdtInspector
    │   ├── DiagnosticMonitorRom.kt   # 553 + Rv32Assembler
    │   └── AnsiTerminalBuffer.kt     # 862
    ├── vm/
    │   ├── VmSessionManager.kt       # 853
    │   ├── VmForegroundService.kt
    │   └── VmRuntimeState.kt         # + FreezableVirtualClock
    └── ui/ screens + components + theme + viewmodel/VmViewModels.kt
app/src/test/...                      # 203 test, 16 kelas
app/src/androidTest/...
```

### 2.2 Permissions & AndroidManifest

`INTERNET`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS`. `MainActivity` `exported=true` + `MAIN`/`LAUNCHER`. `VmForegroundService` `exported=false`, `foregroundServiceType=specialUse`, `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`. `allowBackup=true`, `dataExtractionRules`, `fullBackupContent`, `largeHeap=true`, `supportsRtl`, `configChanges`. **Tidak ada** `usesCleartextTraffic`, `networkSecurityConfig`, `android:debuggable`, `extractNativeLibs`. **Tidak ada komponen exported selain launcher.**

### 2.3 `VmSessionManager` (runtime)

Single active VM; `SupervisorJob`+`Dispatchers.Default`; `activeSessionSequence`; `wakeSignal` `CONFLATED`; `INSTRUCTIONS_PER_SLICE=65_536`; `VmStatus`; `RegisterSnapshot`; `FramebufferState`; `ctrlSticky`/`altSticky`; `sendTerminalBytes` + `mapCtrlByte`; `saveConsoleLogForVm` + kuota; `pause/resume/reset/stop`; `retryBootWithFallbackRam`; `ejectIsoAndSwitchPrimaryDisk`; `onAppBackgrounded` + `notificationPermissionGranted` + `autoPauseInBackground` + `VmForegroundService.isRunning`; `FreezableVirtualClock`; OOM `IntArray` try; `catch (CancellationException) throw` + `catch (t: Throwable)`; `stopInternal`.

### 2.4 Data & storage

- `VmProfile`: `name`, `ramSizeMb`, `cpuThreadCount`, `cpuQuotaPercent`, `cpuThreadPriority`, `storageQuotaMb`, `kernelImageId`, `customDtbImageId`, `attachedIsoImageId`, `targetDiskImageId`, `primaryBootSlot`, `bootArgs`, `clockMhz`, `autoPauseInBackground`, `lastBootedAt`, `architecture`, `engineType`. `ARCH_RISCV64`/`ARCH_RISCV32`; `ENGINE_KERNO_KOTLIN`; `BOOT_SLOT_ISO/DISK`. `normalizeArchitecture`.
- `VmRepository.saveProfile`: `name.trim`, `cpuThreadCount` `1..16`, `cpuQuotaPercent` `10..100`, `storageQuotaMb` `16..8192`, `ramSizeMb` `8..1024`, `clockMhz` `1..10`, `architecture`, `engineType`, `primaryBootSlot`. `canAllocateRamMb`, `validateBootMemoryLayout`, `ejectIsoAndSwitchPrimaryDisk`, `markBooted`. `MIN/MAX`. 
- `LocalImage`: `id`, `name`, `kind`, `sourceType`, `localPath`, `sizeBytes`, `sha256`, `sourceUrl`, `architectureTag`, `createdAt`. `ImageKind`; `ImageSourceType`. `ARCH_RISCV64`/`ARCH_RV32IMA_MMODE_NOMMU`. 
- `ImageRepository`: `images/`, `dtbs/`, `isos/`, `disks/`, `vms/vm_<id>/`; `importFromSaf`; `downloadKernelImage`; `downloadStoreItem`; `resolveCandidateDownloadUrls`; `streamDownloadToFile`; `extractKernelFromZip`/`extractIsoFromZip`; `readImageBytes`; `computeVmStorageUsageBytes`; `saveConsoleLogForVm`; `createEmptyVirtualDisk`; `deleteImage`; `queryDocumentMeta`; `MAX_DTB_BYTES=4MB`, `MAX_KERNEL_BYTES=64MB`, `MAX_ISO_BYTES=4GB`; `defaultHttpClient` 20/60s.
- `StoreCatalog`: **Alpine RV64** `alpine-minirootfs-3.24.4-riscv64.tar.gz` (`DISK_IMAGE`, `expectedSha256=010683...`); **Alpine Linux Standard RV64 ISO** `alpine-standard-3.24.4-riscv64.iso` (`ISO_IMAGE`, `097526...`); **Diagnostic ROM** `BUILTIN_ROM` RV32IMA; `mirrorUrls` `latest-stable` + `dl-cdn.alpinelinux.org`; `StoreCategory`. 
- `UpdateChecker`: `DEFAULT_RELEASES_URL=https://api.github.com/repos/Iky969/vm/releases`; `draft` skip; `tag_name`; `html_url`; `assets` `.apk` `release`/`debug`; `isVersionNewer` `buildN` + semver; `CURRENT_VERSION_NAME=0.1.0`; `CURRENT_BUILD_NUMBER=BuildConfig.VERSION_CODE`; `connectTimeout15 readTimeout20 followRedirects`; `body.string`. 
- `KernoDatabase`: Room `version=4 exportSchema=false`; `MIGRATION_3_4` `targetDiskImageId`, `primaryBootSlot`, `architecture='riscv64'`; `fallbackToDestructiveMigration(dropAllTables=true)`; seed `RV64 Diagnostik` + `Alpine RV64 Workstation` (kernel = **RV32** diag ROM); seed builtin `KernoVM RV32IMA Diagnostic ROM`. 

### 2.5 FDT

`DeviceTreeBuilder`: `FDT_MAGIC=0xD00DFEED`, v17, `memory@80000000`, `/chosen`, `/soc`, UART `ns16550a`, CLINT `riscv,clint0`, syscon `syscon-poweroff`/`syscon-reboot`, `simple-framebuffer` RGB565 640x480, `reserved-memory`, `virtio,mmio`, `bootindex`, `interrupts-extended`, `timebase-frequency`, `DEFAULT_BOOTARGS`. `FdtTargetArch.RISCV64` vs `RISCV32`. `FdtInspector.parse`, `ParsedFdtSummary`, `virtioBlockNodes`, `hasValidMagic`. `FdtInspector` bounds. **(verified correctness issue §5.1)**. 

### 2.6 CPU

`Rv32ImaCpuCore`: RAM `0x80000000`, `IntArray`, regs, CSRs, CLINT, SYSCON, `stepBatch`, `takeTrap`, `readCsr`/`writeCsr`, `loadSlow`/`storeSlow`, `readPhysical*`, `GuestMemoryBus`, RV32M, RV32A `LR/SC/AMO`, `FENCE`, `ECALL`, `EBREAK`, `MRET`, `WFI`, `SFENCE.VMA` trap, `misa`, PMP WARL 0, `testEcallInterceptor`, `BATCH_*`. `GuestMemoryBus` default `readPhysicalU16/U32/U64`. 

---

## 3. Test Lokal

**Android SDK** `/opt/android-sdk`, JDK, Gradle wrapper **9.3.1** tersedia. 

```
cd /data/workspace/vm
./gradlew testDebugUnitTest --no-daemon
```

- **Percobaan pertama `--offline`** gagal: `org.gradle.toolchains.foojay-resolver-convention:1.0.0` tidak di cache. 
- **Online: `BUILD SUCCESSFUL`.** 
- **203 test, 0 failure, 0 error, 1 skipped, 16 kelas.** 
- Termasuk `Rv32ImaCpuComplianceTest`, `VirtioBlockAndIsoTest`, `VirtioNetDeviceTest`, `DeviceTreeAndTerminalTest`, `VmGuardsAndValidationTest`, `StoreCatalogTest`, `UpdateCheckerTest`, `AboutAndUpdateDialogTest`, `ExampleUnitTest`, `ExampleRobolectricTest`, `KernoVmRobolectricTest`, `e2e.M1ComplianceAndHygieneE2ETest`, `e2e.M2EngineDualDriveFdtE2ETest`, `e2e.M3DataFilterCatalogEjectE2ETest`, `e2e.M4UiDualDriveEjectE2ETest`, `e2e.CrossMilestoneWorkflowsE2ETest`. 
- **KSP warning non-fatal.** 
- **CI** menjalankan `./gradlew testDebugUnitTest --no-daemon --stacktrace`. 
- **Verifikasi bug**: scratch `ScratchOobTest` ditambahkan lalu `./gradlew testDebugUnitTest --tests com.example.scratch.ScratchOobTest`, **FAILED** `ArrayIndexOutOfBoundsException: Index 536870911 out of bounds for length 1024` `readRamByteUnchecked(Rv32ImaCpuCore.kt:991)` `loadSlow(Rv32ImaCpuCore.kt:829)`, lalu **scratch dihapus**. 
- **`git status` bersih** sebelum laporan ini. 
- **Tidak dijalankan**: instrumented Android test (tidak ada emulator/device), `assembleRelease`, fuzzing, `connectedAndroidTest`. 

---

## 4. Temuan Keamanan & Supply Chain

Severity: **Tinggi / Sedang / Rendah / Info**. 

### K-1 — **Tinggi**: Kunci signing di-commit + password `android`

- `my-upload-key.jks` (release): **PKCS12, alias `upload`, `storepass=android`, `keypass=android`, verified `keytool -list`**. `debug.keystore`: alias `androiddebugkey`, `android/android`. 
- `.gitignore`: `!my-upload-key.jks`, `!debug.keystore`, `local.properties`, `.env`. 
- `app/build.gradle.kts`:
  - `create("release")`: `KEYSTORE_PATH` ?: `rootDir/my-upload-key.jks`; `STORE_PASSWORD` ?: `"android"`; `KEY_ALIAS` ?: `"upload"`; `KEY_PASSWORD` ?: `"android"`; `release.signingConfig=release`. 
  - `create("debugConfig")`: `keytool -genkeypair ... -keypass android -storepass android`; `storePassword="android"`; `keyAlias="androiddebugkey"`; `keyPassword="android"`. 
  - `isMinifyEnabled=false`. 
- **CI**: `cp .env.example .env`; `keytool -genkeypair ... -storepass android -keypass android`; `STORE_PASSWORD=android KEY_PASSWORD=android`; `assembleRelease`; publish `dist/*` + `SHA256SUMS.txt`; `contents: write`. 
- **Update app**: `UpdateChecker` GitHub Releases + `UpdateNoticeDialog` membuka APK `https`. 
- `docs/RELEASE_SIGNING.md` sendiri bilang *demo-only* + **rekomendasikan** keluarkan, rotate, secrets — **tapi implementasi tidak melakukannya**. 

**Dampak**: kunci privat + password publik + rilis APK → **siapa pun bisa menandatangani APK pengganti**; Android menerima update jika signature match. **Saran**: keluarkan keystore dari VCS & `.gitignore`, `!`, **rotate** kunci baru, `storePassword`/`keyPassword` dari **secrets**, debug dipisah/digenerate, jangan publish prod dengan kunci publik, `isMinifyEnabled=true`, verifikasi asset/signature. 

### K-2 — **Sedang**: Unduhan image boleh `http://` + redirect ke `http`

`ImageRepository.downloadKernelImage` / `downloadStoreItem`: `require(startsWith("https://") || startsWith("http://"))`. `defaultHttpClient().followRedirects(true)`, `followSslRedirects` default `true`. **SHA-256 opsional** untuk URL kustom; katalog `https` + `expectedSha256`. `streamDownloadToFile` Content-Type reject `text/html`/`application/json`, `maxAllowedBytes`, `.part`, cleanup, `ArchitectureValidator`, `extractKernelFromZip` zip-slip check + `maxUncompressed`. 

**Saran**: `https` only, `followSslRedirects=false`, **wajibkan `expectedSha256`** URL kustom, verifikasi sebelum ekstrak, batasi redirect, pin host. 

### K-3 — **Sedang/Rendah**: `openBrowserUrl` tanpa validasi scheme

`AboutDialog.openBrowserUrl`: `Uri.parse(url)`, `Intent.ACTION_VIEW`, `FLAG_ACTIVITY_NEW_TASK`, `runCatching`. URL dari `AppUpdateInfo.downloadUrl`/`htmlUrl`, `parseReleasesJson` `html_url`/`browser_download_url`, `releaseName`/`tagName`; repo link `https://github.com/Iky969/vm`. 

**Saran**: hanya `https`, host allowlist, `CATEGORY_BROWSABLE`, fallback `htmlUrl`, jangan `file:`/`content:`/`intent:`. 

### K-4 — **Sedang**: Android backup menyala + aturan kosong

`allowBackup="true"`, `dataExtractionRules`, `fullBackupContent`, `backup_rules.xml`, `data_extraction_rules.xml` kosong. Room DB + `localPath` + `sourceUrl` + `local_images` + VM `console_*.log` + `vms/` bisa di-backup/transfer. **Saran**: `allowBackup="false"` atau `<exclude>`, `android:fullBackupOnly` review. 

### K-5 — **Sedang**: Room `fallbackToDestructiveMigration(true)` + `exportSchema=false`

`KernoDatabase version=4`, `MIGRATION_3_4` saja, `fallbackToDestructiveMigration(dropAllTables=true)`, `exportSchema=false`. **Upgrade tanpa migration → wipe DB.** **Saran**: `exportSchema=true`, `AutoMigration`/`Migration` lengkap, tanpa destructive. 

### K-6 — **Sedang**: CI shell injection + aksi tidak pinned + `contents: write`

`.github/workflows/build-release.yml`:
- `RAW="${{ inputs.version }}"`, `VER="${RAW#v}"`, `echo "version=${VER}" >> "$GITHUB_OUTPUT"`, `tag=v${VER}`, `is_release`, `tag_name`, `name`, `VER` env + `cp ... "dist/KernoVM-v${VER}-...apk"`, `tag_name`. 
- `GITHUB_REF` tag `VER="${GITHUB_REF#refs/tags/v}"`. 
- `actions/checkout@v4`, `actions/setup-java@v4`, `gradle/actions/setup-gradle@v4`, `actions/upload-artifact@v4`, `softprops/action-gh-release@v2`, `gradle-version`. 
- `permissions: contents: write`. 
- `cp .env.example .env`. `GITHUB_TOKEN`. `APP_VERSION`, `STORE_PASSWORD`, `KEY_PASSWORD`. 

**`workflow_dispatch` version** diekspor langsung ke shell → **command injection**; `GITHUB_OUTPUT` injection. **Saran**: `env: RAW: ${{ inputs.version }}`, `env: ...`, `printf`, validasi `^[0-9A-Za-z.\-+]+$`, pin SHA, `permissions: {}` + `contents: read` + `contents: write` hanya job release, hapus `.env`. 

### K-7 — **Rendah**: `deleteImage` tanpa pembatasan path

`image.localPath` Room → `File(localPath).delete()`; `readImageBytes`/`VirtioBlockDevice` `File(localPath)`. Hanya karena tidak ada exported component, digabung backup → `localPath` crafted. **Saran**: `canonicalPath` di bawah `filesDir`. 

### K-8 — **Rendah**: `catch (t: Throwable)` / `catch (_: Throwable)`

`VmSessionManager`, `VmForegroundService`, `startOrUpdate`, `runCatching`, `FdtInspector`. `CancellationException` dilempar ulang CPU loop, tapi `Throwable` (`OutOfMemoryError`, `Error`) tertelan. **Saran**: `catch (Exception)` + OOM eksplisit. 

### K-9 — **Rendah/Info**: `metadata.json` + scaffolding Gemini tidak cocok

`metadata.json` `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API`, `requestFramePermissions=[]`, `KernoVM`, `Pure-Kotlin RISC-V (RV32IMA)`. `.env.example` `GEMINI_API_KEY=MY_GEMINI_API_KEY`. `google-services` plugin, `MissingGoogleServicesStrategy.WARN`, `googleServices.missing.passthrough=true`. **Tidak ada Firebase/Gemini/API key** di kode; no `google-services.json`. `AboutDialog` "developed with Google AI Studio". Tidak ada secret, tapi klaim keliru. **Saran**: hapus kapabilitas + scaffolding. 

### K-10 — **Rendah**: `UpdateChecker` body tidak bounded

`response.body?.string()`, timeout, `followRedirects`, `runCatching`. **Saran**: batasi byte. 

### K-11 — **Rendah**: `isMinifyEnabled=false` + proguard kosong

Release tidak minify/obfuscate. **Saran**: `isMinifyEnabled=true`, keep rules. 

---

## 5. Temuan Ketepatan Emulator

### 5.1 — **Penting**: RV32IMA core vs klaim RV64

**Inti = `Rv32ImaCpuCore` RV32IMA + Zicsr + Zifencei, `misa=0x40001101`, `MXL=1`, tanpa MMU/PMP.** 

- `VmProfile.ARCH_RISCV64="riscv64"` default; `normalizeArchitecture`; `MIGRATION_3_4` `architecture='riscv64'`; seed `"RV64 Diagnostik"` + `"Alpine RV64 Workstation"` (kernel = **RV32** diagnostic ROM). 
- `FdtTargetArch.RISCV64`: `kernovm,rv64`, `KernoVM RV64`, **`riscv,isa=rv64ima`**, **`mmu-type=riscv,sv39`**; `RISCV32`: `kernovm,rv32ima`, `rv32ima`, `riscv,none`. `VmSessionManager` `fdtTargetArch=RISCV64` unless profile riscv32. 
- `ArchitectureValidator`: `ELF_MACHINE_RISCV=243`; `PE_MACHINE_RISCV32/64`; `e_machine!=243` tolak; **`eiClass!=2` tolak untuk target RV64**; `validateMetadata` **`mentionsRv32 && !mentionsRv64` tolak**; `normalizedTarget==riscv64`; `BLOCKED_ARCH_TOKENS`; `PE_MACHINE_RISCV32` tolak; `bzImage` tolak; El Torito non-RISC-V tolak; `BUILTIN_ROM` lolos. `LocalImage.ARCH_RV32IMA_MMODE_NOMMU`. 
- `StoreCatalog`: **Alpine RV64** + **Alpine RV64 ISO** + RV32 diagnostic. `docs/ONBOARDING` rekomendasikan Alpine RV64. 
- **README**: "RV64 profile schema... RV64 FDT... strict filtering... run No-MMU RISC-V kernels... Alpine RV64..." **tidak bisa boot RV64**. `strings.xml` `CONFIG_RISCV_M_MODE=y CONFIG_MMU=n CONFIG_RISCV_SBI=n`. `DistroPresetCatalog.BUILDROOT_CONFIG_RECIPE` `CONFIG_ARCH_RV32I=y CONFIG_RISCV_M_MODE=y CONFIG_MMU=n CONFIG_RISCV_SBI=n`. 
- `metadata.json` `Pure-Kotlin RISC-V (RV32IMA)`. `AboutDialog` "Emulator Linux RISC-V (**RV32IMA** M-Mode No-MMU)". `VmForegroundService` notifikasi **"RV32IMA aktif"**. `VmForegroundService` KDoc. `VmListViewModel`. 
- **`docs/SUPPORTED_GUESTS.md` sudah jujur**: "profile schema targets RV64, while bundled execution core ... RV32IMA"; "eligible, not guaranteed to boot"; "RV32 images when selected VM profile is RV64 rejected"; "No-MMU". 

**Saran**: konsistenkan. Minimal `FdtTargetArch.RISCV64` → `rv32ima`, `mmu-type=none`, schema riscv32, nama profil, Store, README, notifikasi. **atau implementasi RV64.** 

### 5.2 — **Penting**: CPU OOB `off + width <= ramLimit` integer overflow

`Rv32ImaCpuCore`:

- **STORE fast-path**: `funct3==2 && (off&3)==0 && off>=0 && off + 4 <= ramLimit` → `ramArr[off ushr 2]=value` (~376). 
- **LOAD fast-path**: `funct3==2 && (off&3)==0 && off>=0 && off + 4 <= ramLimit` → `ramArr[off ushr 2]` (~357). 
- **`loadSlow`**: `off = addr - RAM_BASE`; `if (off >= 0 && off + width <= ramLimitBytes)` → `readRamByteUnchecked` / `ram[off ushr 2]` (~814). `addr` Int; `RAM_BASE=0x80000000.toInt()=Int.MIN_VALUE`; **Kotlin Int wrap**. 
- **`storeSlow`**: `if (off >= 0 && off + width <= ramLimitBytes)` → `writeRamByteUnchecked` / `ram[off ushr 2]=` (~916). 

**Contoh verified**: `lw x1, -2(x0)` → `addr=0xFFFFFFFE` → `off=0x7FFFFFFE`, `off+4` wrap → **`ArrayIndexOutOfBoundsException: Index 536870911 out of bounds for length 1024`** at `readRamByteUnchecked(Rv32ImaCpuCore.kt:991)` `loadSlow(...829)`, **bukan `CAUSE_LOAD_ACCESS_FAULT`**. `STORE` analog `CAUSE_STORE_ACCESS_FAULT`. 

**Dampak**: JVM mencegah korupsi memori host; **tidak ada escape host**, tapi pelanggaran **RISC-V** + **crash VM**; di app `catch (t:Throwable)` → `ERROR`. **Saran**: `off <= ramLimit - width` setelah `off >= 0`, `off.toLong() + width`, trap. `readPhysicalByte/Word` sendiri aman `resolveRamOffset`. Misaligned dimodelkan boleh support, tapi **kombinasi overflow** bermasalah. 

### 5.3 — **Sedang**: VirtIO-block `VIRTIO_BLK_T_OUT` bounds overflow

`VirtioBlockDevice.executeRequestChain`:
- `byteOffset = ((sectorHi shl 32) or sectorLo) * 512L`. 
- `sector` u64 → `Long`; **Long overflow** `*512L`. 
- `rawBufLen` `MAX_BUFFER_BYTES=65536`, `coerceIn(0, MAX_BUFFER_BYTES)`, `statusCode=IOERR`. 
- `if (readOnly || byteOffset < 0L || (byteOffset + bufLen > sizeBytes))`. **`byteOffset + bufLen` Long overflow** → check salah → `raf.seek(byteOffset); raf.write(data)`. 
- `raf.readFully` EOF **tidak ditangkap**; `IOException` tidak di-`try`. `sizeBytes=backingFile.length()`. `synchronized(raf)`. 

**Dampak**: hanya **file image VM sendiri**, **bukan escape host**; batas tulis rusak + `IOException` + ekstensi image. **Saran**: `byteOffset > sizeBytes - bufLen`, `byteOffset<0`, `sector` range, `try/catch`, jangan tulis setelah check salah. Pembacaan `IN` `sizeBytes - byteOffset` aman. `VIRTIO_BLK_T_FLUSH`, `readOnly`, `QUEUE_MAX_SIZE=64`, `guard`, `lastAvailIdx`, `used`, `desc` bounds aman. 

### 5.4 — **Sedang/Rendah**: Framebuffer `captureFramebufferBitmap` overflow + tanpa runCatching

`VmSessionManager`: `startOffset + (totalPixels * 2) > core.ramSizeBytes`. `startOffset` Int + `totalPixels*2` Int; `ramSizeBytes` Long; **overflow**. `startOffset = fbPhysAddr - ramBase`; `fbPhysAddr=fb.baseAddress.toInt()`; `fb.baseAddress` dari **custom DTB** `resolvedFbAddr` (`parsedReg and 0xFFFFFFFF`). `ram[startWord + wordIdx]`. `startOffset < 0`. 

`ConsoleScreen.FramebufferCanvasArea` `LaunchedEffect { while(isRunning){ fbBitmap=onCaptureBitmap(); delay(66)}}` **tanpa `runCatching`**; `ConsoleViewModel.captureFramebufferBitmap`. **`AIOOBE` bisa mematikan UI.** **Saran**: `Long`, `coerce`, `runCatching`, validasi `baseAddress`. 

### 5.5 — **Sedang/Rendah**: Terminal ANSI CSI param tidak divalidasi

`AnsiTerminalBuffer`:
- `p()` `params...toIntOrNull() ?: 0`, `if v==0 default`, **v bisa negatif/huge**; CSI 64, split, tidak ada cap nilai. 
- `'A' CUU` `(cursorRow - p).coerceAtLeast(scrollTop)` no upper. `'B' CUD` `(cursorRow + p).coerceAtMost(scrollBottom)` no lower + Int overflow. `'C' CUF` `(cursorCol + p).coerceAtMost(cols-1)` no lower + overflow. `'D' CUB` `(cursorCol - p).coerceAtLeast(0)` no upper. `'G/H/f'` `coerceIn`. 
- `'S' scrollUp` / `'T' scrollDown` `repeat(count)`, `count.coerceAtLeast(1)`, **no upper** → `ESC[2147483647S` **DoS**. 
- `'@' ICH`, `'P' DCH`, `'L' IL`, `'M' DL` `count=p...coerceAtMost(...)` no lower → index OOB. 
- `applySgr`, `xterm256Color coerceIn`. `scrollback` 1500. OSC `windowTitle` max 256. Compose `Text`, tidak HTML. 
- **Guest output UART tidak tepercaya** (`onTxByte`). Di app exception dimakan `catch t`; `appendString` dari app aman. 

**Saran**: clamp `0..`, `repeat(count.coerceIn(0, rows))`, `cursor` `coerceIn`, `try/catch`. 

### 5.6 — **Sedang**: WFI "zero-busy-spin" tidak benar

`Rv32ImaCpuCore.WFI` `syncInterrupts`, `isWfiWaiting=true`, `BATCH_WFI`; `syncInterrupts` `(mip and mie)!=0` clears; `mip`. **`VmSessionManager.BATCH_WFI`**: `core.syncInterrupts`, `core.wakeFromWfi()`, flush, **`yield()`, tidak `wakeSignal.receive()`**, tidak kuota; `WFI_MAX_SLEEP_MS` tak dipakai. `DiagnosticMonitorRom` `wfi; j read_char`, `halt_loop`. 

**Klaim**: `VmSessionManager` KDoc "Zero-busy-spin WFI parking..."; README "Parks cleanly via WFI near-0% idle CPU." **Busy-spin + baterai.** **Saran**: `wakeSignal.receive()` + timeout timer, jangan `wakeFromWfi`. 

### 5.7 — **Rendah**: Privilege/CSR tidak lengkap vs RISC-V

`privilegeMode` `PRIVILEGE_U`/`PRIVILEGE_M`; `MRET` → U; `mstatus.MPP`. **`readCsr`/`writeCsr` tidak cek privilege**; `medeleg=0`, `mideleg=0`; `mstatus` filter; `mstatush=0`; `mip` write tidak apply `value`; `MISA` noop; `PMP WARL 0`; tidak ada MMU; `mideleg/medeleg` no S; **`MRET` dari U tidak trap**; `mcounteren`; `mcycle/minstret`. 

Klaim "**M-Mode No-MMU**". **Tidak ada isolasi**, tapi tidak sesuai spesifikasi. **Tidak ada escape host**. **Saran**: drop U atau CSR privilege + PMP + `MRET`. 

### 5.8 — **Rendah**: `cpuThreadCount`, `cpuQuotaPercent`, `cpuThreadPriority` klaim

- `VmProfile.cpuThreadCount` `1..min(4,hostCores)`; `VmRepository` `1..16`, `maxSupportedCpuThreads` `1..4`, `SUPPORTED_CPU_THREAD_OPTIONS=1,2,4`; **tidak ada worker threading** `VmSessionManager` `Dispatchers.Default`. 
- `cpuQuotaPercent` `Entities` `25..100`, `MIN_CPU_QUOTA=10`, `SUPPORTED_CPU_QUOTA_STEPS=25,50,75,85,100`; throttle `wakeSignal.receive` `withTimeoutOrNull max35ms`, hanya `BATCH_OK`, `sliceElapsedNs`. 
- `cpuThreadPriority` `Process.setThreadPriority`. 
- `clockMhz` `1..10`, `timebase-frequency`. `clockSourceUs`. 

**Honesty + reliability.** 

### 5.9 — **Rendah**: `readImageBytes` `file.readBytes()`

`ImageRepository` kernel + custom DTB; `largeHeap`; batas import tapi file bisa berubah; `require`. OOM. `readImageBytes` `DiagnosticMonitorRom.binary`. **Saran**: cap + `readAtMost`. 

### 5.10 — **Rendah**: `createEmptyVirtualDisk` sha256 palsu

`sha256 = SHA-256("$safeFileName:$sizeBytes")`, bukan isi disk. `LocalImage.sha256`, UI "SHA-256". `RandomAccessFile.setLength`, `sizeMb coerceIn(4,1024)`. `sourceType=SAF_IMPORT`. **Saran**: `n/a` atau hitung. 

### 5.11 — **Rendah**: `ArchitectureValidator` "strictly reject non-RISC-V" tidak sepenuhnya

`inspectBinaryHeader` akhir `accepted "Biner mentah diterima."`. **Raw biner non-RISC-V** (bukan ELF/bzImage/PE/RISC-V magic) lolos; `DISK_IMAGE` raw lolos. `validateMetadata` filename. `docs` "eligible not guaranteed". **gzip/tar scan 64 entry + probe 512**, bukan semua. `FdtInspector`, `Iso9660Inspector` baik. 

### 5.12 — **Rendah**: `ejectIsoAndSwitchPrimaryDisk` rebuild FDT tidak reload/reset

`activeDtbBytes=rebuiltDtb`, `activeVirtioBlk=null`, `detach`, `updateBootIndex(0)`, `virtioBlockNodes`. **Guest sedang jalan tidak re-read FDT**; hanya `BATCH_REBOOT` memakai `activeDtbBytes`. Docs klaim "rebuilds FDT without /dev/vda". 

### 5.13 — **Rendah**: `VmSessionManager.stopInternal` double-close + `isActive`

`oldRunner?.cancel()` lalu `if (oldRunner == null || !oldRunner.isActive)`; `cancel` → `isActive=false`; close; `bootAndRunLoop.finally` close. `VirtioBlockDevice.close` `runCatching` idempotent `isDetached`; **race** `processQueue`/`close`, `writeRegister` cek sebelum `processQueue`. `activeVirtioNet?.reset`. **Saran**: `join`, close sekali, `isDetached`. 

### 5.14 — **Rendah**: `VirtioBlockDevice` `raf` EOF + close race

`raf.readFully`; `sizeBytes` sekali; `synchronized(raf)`; `EOFException`; `IOException`. `detach()` `reset+close`. 

### 5.15 — **Info**: `GuestMemoryBus` DMA aman

`readPhysicalByte/Word` `resolveRamOffset`; `addr+1/+4` Long; `readPhysicalU64`; `writePhysical*`; out-of-range read `0`, write drop. **`bufAddr`/`desc`** dari guest **tidak** menulis di luar RAM. 

### 5.16 — **Info**: VirtIO-net tidak membuka socket host

`VirtioNetDevice` user-space fake; **ARP responder** `52:54:00:12:34:01`; **ICMP Echo** RFC1071; `loopbackEnabled`; `onPacketTransmitted`; `pendingRxPackets` max32; `MAX_BUFFER_BYTES`; `guard`; `VIRTIO_NET_F_MAC/STATUS`, `VIRTIO_F_VERSION_1`; MAC; MTU1500. **Tidak ada host networking.** `handleOutgoingPacket`. 

### 5.17 — **Info**: `AnsiTerminalBuffer` robust umum

`synchronized`, `reset` reentrant, `snapshot`, `setTheme`, UTF-8 streaming, OSC terminated, CSI 64, `clamp`. `windowTitle`. **Lihat 5.5.** 

### 5.18 — **Info**: `DiagnosticMonitorRom` + `Rv32Assembler`

Hand-assembled RV32IMA; `UART`, `misa`, `FDT magic`, `CLINT`, `WFI`, `SYSCON`, `help info time disk clear reboot poweroff`, `streq`, `puthex`, `la`, fixups. `BUILTIN_IMAGE_ID=-1`, `sha256`. `mtime 1MHz`. Klaim docs `help/info/time/clear/reboot/poweroff` tapi `disk` ekstra. `mode_notice`. **RV32 vs RV64.** 

---

## 6. Temuan Reliability & Quality

- **`catch (t: Throwable)`.** 
- **`stopInternal`.** 
- **`captureFramebufferBitmap`.** 
- **`stopForegroundService`.** `VmForegroundService.catch Throwable`, `startOrUpdate`, `stop`. `notificationPermissionGranted`, `autoPause`, `ON_STOP`. `PendingIntent`. `not exported`. 
- **`FreezableVirtualClock`.** `totalNs * clockMhz / 1000`; `clockMhz 1..10`. `pause/resume`, `mtimecmp`. 
- **Room.** 
- **`readImageBytes`.** 
- **`UpdateChecker`.** 
- **`ImageRepository`.** `part`, `renameTo` + `copyTo`, cleanup, `ensureActive`, `CancellationException`, `SHA-256`, `Content-Type`, `max`, `ZipInputStream`, `entryName` check + fixed dest, `maxUncompressed`, `name` sanitize + timestamp, no traversal. **`readImageBytes` + `createEmptyVirtualDisk` + `deleteImage`.** 
- **`ArchitectureValidator`.** 
- **`VmRepository`.** `canAllocateRamMb`, `validateBootMemoryLayout`, `MIN/MAX`. `ramSizeMb.toLong`. `ramBytes*2`. `kernelSize+dtb+headroom`. `dtbOffset`. `loadBytesIntoRam`. `wordCount`. `effectiveRamBytes` custom DTB `maxOf`. `wordCount=(effectiveRamBytes ushr 2).toInt`. `ramLimit`. **Potential edge** non-multiple-of-4 `effectiveRamBytes` dari DTB → `require`. 
- **`VmSessionManager` `catch`.** 
- **`MainActivity`.** 
- **`AnsiTerminalBuffer`.** 
- **`Uart8250`.** `rxLock`, `RX_BUFFER_CAPACITY=4096`, `DLAB`, `LSR`, `IER`, `FCR`, `MCR`, `MSR`, `SCR`, `onTxByte`, `onRxAvailable`, `reset`. `pushRx` drop. 
- **`VirtioBlockDevice`.** `QUEUE_MAX_SIZE=64`, `VIRTQ_DESC_F_NEXT`, `guard`, `status`, `interrupt`, `reset`, `detach`, `close`, `MAX_BUFFER_BYTES`, `VIRTIO_BLK_T_*`, `VIRTIO_BLK_S_*`, `readOnly`, `isDetached`, `queueNum`. `Iso9660Inspector`. **`VirtioNetDevice`.** 
- **`FdtInspector`.** 
- **UI.** Compose; `rememberLauncherForActivityResult` `POST_NOTIFICATIONS`; `StorageScreen`; `TerminalInputBridge`; `captureFramebufferBitmap`; `openBrowserUrl`; `UpdateNoticeDialog`; `AboutDialog`; `VmEditorDialog`; `ImageManagerScreen`; `StoreScreen`. **`TerminalInputView`.** (Tidak ada WebView, tidak ada `JavaScriptInterface`.) 

---

## 7. Temuan Build / CI / Dependency / Docs

### Gradle

`app/build.gradle.kts`; `kotlin-android`/`kotlin-compose`/KSP/google-services; `compileSdk release(36) minorApiLevel=1`; `minSdk24 targetSdk36`; `applicationId`; `versionCode=GITHUB_RUN_NUMBER`, `versionName=APP_VERSION` `0.1.0`, `BUILD_NUMBER`; `testInstrumentationRunner`; `signingConfigs`; `isMinifyEnabled=false`; `proguard`; `compileOptions 11`; `compose`, `buildConfig`; `isIncludeAndroidResources`; `dependenciesInfo`; `MissingGoogleServicesStrategy`. 

`settings.gradle.kts`: `FAIL_ON_PROJECT_REPOS`, `google()`, `mavenCentral()`, `gradlePluginPortal`, `foojay-resolver-convention 1.0.0`. `gradle-wrapper` `gradle-9.3.1-bin.zip`, `validateDistributionUrl=true`. `gradle.properties`. `libs.versions.toml`. 

**Versi**: `agp 9.1.1`, `kotlin 2.4.21`, `ksp 2.3.5`, `room 2.7.0`, `okhttp 4.10.0`, `composeBom 2024.09.00`, `lifecycle 2.8.7`, `navigation 2.8.9`, `googleServices 4.5.0`, `coroutines 1.10.2`, `junit 4.13.2`, `robolectric 4.16.1`. 

**Dependency tidak dipakai** di `app`: `coil`, `retrofit`, `moshi`, `firebase`, `accompanist`, `play-services-location`, `camera`, `credentials`, `googleid`, `datastore`, `secrets`, `logging-interceptor`. **Kualitas.** 

### CI

`.github/workflows/build-release.yml`. **(verified sudah di §K-6).** `app/build...`. `gradle-version 9.3.1`. `keytool`. `APP_VERSION`. `STORE_PASSWORD`. `KEY_PASSWORD`. `GITHUB_TOKEN`. `tag_name`. `SHA256SUMS`. `dist`. `is_release`. 

### Android

Manifest. backup. `PendingIntent`. `no JNI`. `no cleartext`. `no networkSecurityConfig`. `no allowClearUserData`. `no android:debuggable`. `no extractNativeLibs`. `largeHeap`. `no READ/WRITE_EXTERNAL_STORAGE`, no `MANAGE_EXTERNAL_STORAGE`. **SAF.** 

### Docs / lisensi / metadata

README; `SUPPORTED_GUESTS`; `ONBOARDING`; `RELEASE_SIGNING`; `REFERENCE_FINDINGS`. **RV32/RV64 inconsistent.** `metadata`. `.env.example`. `NOTICE`. `THIRD_PARTY`. `LICENSE`. `M1Compliance`. `strings`. 

---

## 8. Prioritas Perbaikan

1. **Signing**: keluarkan `my-upload-key.jks` + `debug.keystore`, `.gitignore`, **rotate**, secrets, jangan publish prod kunci publik; `isMinifyEnabled=true`; verifikasi. 
2. **RV32/RV64**: konsistenkan. `FdtTargetArch.RISCV64` → `rv32ima`/`none`; schema riscv32; nama; Store; README; notifikasi. 
3. **CPU bounds**: `off <= ramLimit - width` + `LOAD/STORE_ACCESS_FAULT`. 
4. **VirtIO**: safe `byteOffset + bufLen`, sector, `IOException`, `readFully`. 
5. **ANSI**: clamp + `repeat`. 
6. **Framebuffer**: `Long` + `runCatching` + validasi. 
7. **WFI**: park. 
8. **Privilege**: drop U atau CSR + PMP + `MRET`. 
9. **HTTPS + SHA-256 + `followSslRedirects=false` + scheme + `openBrowserUrl`.** 
10. **Room**: `exportSchema`, migration, tanpa destructive; backup exclude. 
11. **CI**: `env`, validasi, pin, `permissions`, hapus `.env`. 
12. **`catch Throwable` → `Exception` + OOM**, `stopInternal`. 
13. **Gemini/metadata**. 
14. **`readImageBytes`, `createEmptyVirtualDisk`, `deleteImage`, `UpdateChecker`, `cpuThreadCount`, `cpuQuotaPercent`, WFI, honesty.** 

---

## 9. Catatan Batas Audit

- **Tidak ada perubahan kode repo**; scratch test dihapus; laporan ini file baru. 
- **Ketepatan emulator** review kode + **1 test scratch verified**. VirtIO/framebuffer/ANSI overflow **berbasis analisis kode**, belum di-repro. Banyak belum di-fuzz. 
- **Keamanan host**: JVM; **tidak ada JNI**; `GuestMemoryBus` membatasi DMA; `RandomAccessFile` hanya image VM; **tidak ada socket host**. 
- **Tidak ada Android device/emulator.** Instrumented test tidak dijalankan. `assembleRelease` penuh tidak dijalankan. 
- **`catch (t: Throwable)`** di app memitigasi crash CPU AIOOBE → `ERROR`, **tapi bukan perbaikan spesifikasi**. 
- **`docs/SUPPORTED_GUESTS.md`** paling jujur soal batasan; **README/UI/metadata tidak selalu.** 
- **Bahasa**: laporan Indonesia; pesan validator Indonesia. 

---

---

## 10. Audit UI Layer (Compose) — hasil review mendalam

Scope: `app/src/main/java/com/example/ui/screens/ConsoleScreen.kt`, `StoreScreen.kt`, `ImageManagerScreen.kt`, `VmListScreen.kt`, `VmEditorDialog.kt`, `app/src/main/java/com/example/ui/components/TerminalInputView.kt`. Cross-checked dengan `Rv32ImaCpuCore`, `VmSessionManager`, `DeviceTreeBuilder`, `Entities`, `VmRepository`, `ImageRepository`, `ArchitectureValidator`, `StoreCatalog`, `VmViewModels`, `Uart8250`, `AboutDialog`, `VmForegroundService`, `AndroidManifest`, `app/build.gradle.kts`. **Tidak ada `WebView`, `JavaScriptInterface`, `FileProvider`, `Intent`/`startActivity`/`ACTION_VIEW`/`Uri.parse` di dalam 6 file; tidak ada secrets/keys hardcoded di UI; file I/O lewat SAF + `ImageRepository`.** 

### Ground truth arsitektur

Inti = **`Rv32ImaCpuCore` RV32IMA + Zicsr + Zifencei M-Mode No-MMU, single-hart, XLEN=32**, `regs=IntArray(32)`, `pc:Int`, `RAM_BASE=0x80000000`, **`misa=0x40001101` (MXL=1)**; `VmSessionManager` selalu membuat `Rv32ImaCpuCore`, `reset(hartId=0)`, `misa=Rv32ImaCpuCore.MISA_RV32IMA`. **Tidak ada RV64 execution.** RV64 hanya string `VmProfile.ARCH_RISCV64` + FDT. `mode_notice` `CONFIG_MMU=n CONFIG_RISCV_SBI=n`. 

### Keamanan UI

- **Intent injection reachable dari `VmListScreen`.** `VmListScreen` `UpdateNoticeDialog` confirm → `openBrowserUrl`. `AboutDialog.openBrowserUrl` `Intent(ACTION_VIEW, Uri.parse(url))` `FLAG_ACTIVITY_NEW_TASK`, **tanpa scheme allowlist**, `runCatching`. `targetUrl=downloadUrl ?: htmlUrl`; sumber GitHub release tanpa `https` validation; `downloadUrl.endsWith(".apk")` hanya label. Bisa `file:`/`content:`/`intent:`/app lain jika release kompromi. **Saran**: `https` only + host allowlist + `CATEGORY_BROWSABLE`. 
- **HTTPS tidak dipaksa.** `ImageManagerScreen` label `"URL HTTPS Immutable"` tapi `enabled = url.trim().startsWith("http")`; downstream `ImageRepository` `https:// || http://`. **SHA-256 opsional.** 
- **Secrets.** Tidak ada di UI, tapi **`my-upload-key.jks` + `debug.keystore` committed**; `app/build.gradle.kts` fallback `storePassword="android"`, `keyPassword="android"`, `keyAlias="upload"`, `keyAlias="androiddebugkey"`, `storeFile=rootDir/...`; `keytool -list` `android`. `android:allowBackup="true"`. 
- **Terminal.** `TerminalInputView` `TYPE_TEXT_VARIATION_VISIBLE_PASSWORD | NO_SUGGESTIONS`, `IME_FLAG_NO_EXTRACT_UI`, `NO_FULLSCREEN`, `ACTION_NONE`; tidak `NO_PERSONALIZED_LEARNING`. `ConsoleScreen` copy **full guest log** ke clipboard. Password di-guest tetap ke UART. 
- **File.** SAF `OpenDocument("*/*")`, no MIME; `queryDocumentMeta` swallow; `declaredSize` tidak dipercaya. `ImageManagerScreen` delete image **tanpa konfirmasi**. `ImageRepository.deleteImage` `File(localPath).delete()` + DB, **ignore result**, **tidak cek referensi `VmProfile`** (`kernelImageId`, `customDtbImageId`, `attachedIsoImageId`, `targetDiskImageId`), hanya `BUILTIN_IMAGE_ID`. Kontrast profile delete `VmListScreen` konfirmasi. `CreateVirtualDiskDialog` name tidak validasi. `openBrowserUrl` `as ClipboardManager`. 

### Ketepatan UI

- **`deleteSurroundingText`** `count = beforeLength.coerceAtLeast(1)`, selalu ≥1 `0x7F`, **`afterLength` diabaikan**, UTF-16 bukan code point. 
- **Composing** kirim `repeat(lastComposing.length)` `0x7F` + re-emit; `lastComposing.length` UTF-16 vs UTF-8; `newCursorPosition` diabaikan; `\n`→`\r` tanpa collapse `\r\n`. 
- **Hardware key** `utf16CodePoint`→`toChar()` truncation; `unicode.toChar()`; CTRL; `Key.MoveHome/End/PageUp/PageDown`; no `ACTION_MULTIPLE`. 
- **Framebuffer** re-capture + `Bitmap` setiap ~66 ms, **tidak `recycle()`**; baca `core.ram` tanpa sync; **`Modifier.aspectRatio(width/height)` tidak guard `height=0`/`NaN`/`Inf`**; `Long.toInt` `fbPhysAddr`. 
- **`ByteArray(count)` OOM** `count=beforeLength.coerceAtLeast(1)` no upper. 
- `VmListScreen`/`StoreScreen` `Slider` `coerceIn`, `stepSize`≠0; `CustomLimitInputDialog` `Char.isDigit` Unicode vs `toIntOrNull` ASCII. 
- `CustomUrlDownloadDialog` `url` untrimmed, `name` no validate, `sha256` `isNotBlank` (repo `^[0-9a-f]{64}$`). `CreateVirtualDiskDialog` `sizeMb coerceIn(4,512)`. `VmEditorDialog` `name`/`description`/`bootArgs` no validation. 

### Klaim hardcoded bertentangan dengan RV32IMA / RV64

- `VmListScreen` **"KernoVM // RV64"**, **"Emulator Linux RISC-V 64-bit (RV64)"** vs `"RV32IMA M-Mode No-MMU"`. `name.ifBlank{"RV64 VM"}`. 
- `VmEditorDialog` chip **"RISC-V 64-bit (RV64)"**, `selectedArch != ARCH_RISCV32`, **hanya RV64 chip**, `"Target RV64 aktif"`, `"RV32IMA berjalan single-hart"`, `"Alpine Linux RV64"`, `"Alpine RV64 Rootfs"`. 
- `ConsoleScreen` hardcoded **"RV32IMA"** vs `targetArchitecture.uppercase()` **"RISCV64"** vs `misa=0x40001101`. 
- `StoreScreen` **"ISO & Rootfs (RV64)"**, **"RISC-V 64-bit"**, `StoreCatalog` **riscv64 Alpine** + `ARCH_RISCV64`, vs `"RV32IMA No-MMU"`. 
- `ImageManagerScreen` **"Dual-Drive RV64"**, `architectureTag` `ARCH_RISCV64`, `LocalImage.ARCH_RISCV64="RISC-V 64-bit (RV64)"`, `name.ifBlank{"Custom RV32 Kernel"}` vs `VmViewModels` `"linux_rv64_image"`. `CustomUrlDownloadDialog` `"Custom RV32 Kernel"`. 
- `VmRepository.architecture` default `riscv64`, `FdtTargetArch.RISCV64` **`rv64ima` + `riscv,sv39`** vs **RV32IMA No-MMU**; `RISCV32` `rv32ima`/`none`. `ArchitectureValidator` tolak RV32-ELF untuk target RV64 tapi core RV32; raw diterima. `ram_only_notice` RAM-only vs `/dev/vdb` read-write. `cpuThreadCount` 1..16 vs **single-hart + single thread + `maxSupportedCpuThreads≤4`**; `cpuQuotaPercent` satu-satunya throttle. `ARCH_RISCV32` ada tapi UI no RV32 chip. `clockMhz=1`. `ttyS0`,`/dev/vda`,`/dev/vdb`,`/dev/fb0`,`RGB565`,`640x480`,`CLINT`,`SYSCON` hardcoded. `VmForegroundService` `"RV32IMA aktif"`. 
- `StoreScreen` `VerifiedUser` + `"SHA-256"` juga untuk **disk virtual sintetis** `createEmptyVirtualDisk` sha = `SHA-256("$safeFileName:$sizeBytes")`. 

### Crash risks UI

`aspectRatio`, `ByteArray`, `Bitmap`, `as ClipboardManager`, `LaunchedEffect`, `subList`, `Slider`, `Locale.US`, `ABI_NAMES`. **No WebView.** 

### No findings in scope

No `WebView`, no JS, no `FileProvider`, no external-file intents, no secrets, no `MANAGE_EXTERNAL_STORAGE`. 

---

---

> **Catatan repo migrasi (2026-12-03):** repo remote eksperimental `Iky969/vm` (dengan rilis `v0.1.0`, history, keystore ter-commit) **dihapus**; repo baru profesional **`Iky969/kernovm`** dibuat (public, `main`, topics, description jelas, README profesional tanpa emoji); referensi `Iky969/vm`→`Iky969/kernovm` diperbarui di kode/test/docs/CI; riwayat **di-scrub keystore** + kunci **dirotasi**; rilis profesional **`v0.1.0`** + APK ter-build + `SHA256SUMS.txt` di `Iky969/kernovm`. Bagian ini merujuk audit asli repo `Iky969/vm` @ `7e56cb2`.

*Laporan ini dihasilkan dari review full repo `Iky969/vm` @ `7e56cb2` + `./gradlew testDebugUnitTest`. Tidak ada klaim runtime Android device.*

---

## 10. Penyelesaian (Resolusi) — hasil kerja

> **Tanggal penyelesaian:** 2026-12-03  
> **Metode:** 15 subagent paralel pada file **disjoint** (tidak tumpang tindih), lalu verifikasi `./gradlew testDebugUnitTest`, `assembleDebug`, `assembleRelease`.  
> **Hasil verifikasi:** `testDebugUnitTest` **BUILD SUCCESSFUL — 203 test, 0 failure, 0 error, 1 skipped**; `assembleDebug` + `assembleRelease` (R8 minify) **BUILD SUCCESSFUL**; test lama yang menegakkan perilaku salah disesuaikan (FDT RV32, migrasi 3→4→5, atribusi K-9), **tidak** dihapus. Tidak ada perubahan perilaku yang "memalsukan" test. CI SHA pinning diverifikasi `git ls-remote`.  
> **Tidak** rewrite git history; kunci yang sudah ter-commit hanya dikeluarkan dari working tree + gitignore; rotasi tetap wajib (lihat K-1).

### Diselesaikan penuh

- **K-1 (selesai, local):** `my-upload-key.jks` + `debug.keystore` **dihapus** dari working tree & gitignore & **scrub dari SELURUH git history via `git filter-repo --invert-paths`** (`git rev-list --all` bersih; repo baru + diizinkan; **tidak** auto force-push ke `origin`, lakukan `git push --force` setelah review); **kunci DIROTASI**: keystore **JKS baru** di **luar repo** `~/.kernovm-secrets/kernovm-upload-key.jks`, password acak mode-600 `keystore.properties`, **tidak dicetak/dicommit**; password `android` default **dihapus**; release dari `KEYSTORE_PATH`/`STORE_PASSWORD`/`KEY_ALIAS`/`KEY_PASSWORD` (env/secrets; CI `secrets.*`); **rilis teruji ditandatangani `CN=KernoVM Release...` + `apksigner verify` OK**; unsigned fallback jika tak ada keystore; debug pakai `~/.android/debug.keystore`; CI keytool `android` dihapus; KDoc "Do not remove signingConfigs"/AI Studio dihapus. **Residual keamanan:** kunci lama sudah pernah publik di `origin`; scrub local + rotasi + force-push + hapus secret di remote + Play upload-key reset direkomendasikan; **tidak** mengarang/membocorkan password.  
- **K-2:** `https` only; `followSslRedirects=false`; re-validasi scheme pasca-redirect; Content-Type/`max`/`.part`/zip-slip/SHA-256 dipertahankan. **Residual:** `expectedSha256` opsional untuk URL kustom (direkomendasikan wajib) + pin host (tidak dipaksa).
- **K-3:** `openBrowserUrl` hanya `https`, host non-kosong, `CATEGORY_BROWSABLE`, `runCatching`; `parseReleasesJson`/`UpdateChecker` filter `html_url`/`browser_download_url` `.apk` https.
- **K-4:** `allowBackup=false` + exclude root di `backup_rules` + `data_extraction_rules` (cloud-backup + device-transfer).
- **K-5:** Room `version=5`, `exportSchema=true`, `app/schemas/...5.json`, `MIGRATION_3_4`+`MIGRATION_4_5`, **`fallbackToDestructiveMigration` dihapus**, `room.schemaLocation`. **Residual:** skema masih `version 5` migrasi aditif; `MIGRATION_4_5` no-op. 
- **K-6:** `env`, validasi `^[0-9A-Za-z.+-]+$`, `printf`, `set -euo pipefail`, `permissions:{}`+`contents:read`+release-only `contents:write`, **SHA-pinned** actions (verified `git ls-remote`), keystore dihapus, `.env` tidak disalin. **Residual:** `workflow_dispatch` tetap butuh `secrets.KEYSTORE_*` untuk release bertanda tangan. 
- **K-7:** `deleteImage` `canonicalPath` di bawah `filesDir`/`cacheDir`/external app dir; `..`/symlink-safe; else hanya hapus baris DB.
- **K-8 (selesai):** `catch (t:Throwable)`/`catch(_:Throwable)` → `catch (Exception)` + `CancellationException` rethrow + **OOM eksplisit**; `kotlin.runCatching` (menelan `Throwable` + `CancellationException`) → **`com.example.runCatchingSafe`** (catch `Exception`, `CancellationException` rethrow, `Error`/OOM tidak tertelan, `Result` API sama) — **11 file, 63 panggilan**. `kotlin.runCatching` tersisa hanya referensi KDoc. 
- **K-9:** hapus `google-services` plugin + `googleServices` + `MissingGoogleServicesStrategy`, `GOOGLE` scaffolding; `metadata.json` `majorCapabilities=[]`; `.env.example` Gemini dihapus; `GEMINI_API_KEY`; **"developed with Google AI Studio"**/**"scaffolded using Google AI Studio"** dihapus (app+docs+test vakum diperbaiki); `googleServices`+`google-services`+`play-services-location` dibersihkan dari `libs.versions.toml` + root plugin. 
- **K-10:** `UpdateChecker` bounded read (`MAX_RELEASES_BYTES`, `readBoundedString`, `contentLength`, streaming `maxBytes+1`).
- **K-11:** `isMinifyEnabled=true` + proguard keep/`dontwarn` (Room/Kotlin/coroutines/OkHttp/Compose).
- **§5.2 CPU OOB:** off + width overflow diperbaiki `off<=ramLimit-width` + `Long` + unsigned `RAM_BASE_LONG`; instruction fetch `Long`; **RISC-V trap** `CAUSE_LOAD_ACCESS_FAULT`/`CAUSE_STORE_ACCESS_FAULT`/`CAUSE_INSN_ACCESS_FAULT`, **bukan AIOOBE**. 
- **§5.3 VirtIO-block:** sector `u64` reject overflow; `byteOffset>sizeBytes-bufLen`; `bufLen` clamp; `try/catch IOException/EOF`; `readFully` aman; tulis hanya jika check pass; advance-on-success; FLUSH guarded. 
- **§5.4 framebuffer:** `Long`, total/2/bytesNeeded guard, `baseAddress` `0xFFFFFFFF` no `.toInt()`, alignment, `ramSizeBytes`, `runCatching`, OOM, UI `LaunchedEffect` `runCatching`. 
- **§5.5 ANSI:** `MAX_CSI_PARAM`, `p()` clamp, `coerceIn`, `repeat` cap `1..region`, CUB/CUD bounds, ICH/DCH/IL/DL lower bound, no Int overflow; CSI/OSC caps tetap. 
- **§5.6 WFI:** **parking sebenarnya** `withTimeoutOrNull(wakeSignal.receive())`, **tidak** `wakeFromWfi` paksa, `syncInterrupts`, `remainingTimerTicks`, cap `WFI_MAX_SLEEP_MS`, UART RX/timer/control wake; KDoc diperbaiki. **Residual:** "near-0% idle CPU" diganti honesty. 
- **§5.7 privilege/CSR:** CSR machine require M; U-mode `mcounteren`; writeCsr require M; **MRET from U trap**; `mip` read-only pure-M; medeleg/mideleg 0. **Residual (§5.7 tetap Rendah):** tidak menambah MMU/PMP atau melepas U-mode penuh; `misa` WARL 0x40001101. 
- **§5.8 honesty:** `cpuThreadCount` single-hart + I/O (tidak menambah hart), `cpuQuotaPercent` **10..100** (bukan 25), `MIN_CPU_QUOTA=10`, honest strings/KDoc; **tidak** mengimplementasi multi-hart/worker CPU threading. **Residual:** `cpuThreadCount` skema tetap 1..16 + `SUPPORTED_*` subset untuk UI; `cpuThreadPriority` `Process.setThreadPriority`. 
- **§5.9 `readImageBytes`:** `readAtMost` + per-kind cap (DTB 4MB/kernel 64MB/4GB). 
- **§5.10 `createEmptyVirtualDisk`:** sha256 `"n/a"`, tidak palsu. 
- **§5.13 stopInternal:** cancel + **close sekali** (`hadActiveRunner`, null, `isDetached`, `finally` + idempotent close), no double-close (relies on `VirtioBlockDevice.close` idempotent). 
- **§5.14 VirtIO close:** idempotent `close`, `isDetached`, `synchronized`, `runCatching`. 
- **`catch Throwable`** sweep; **K-8 OOM**. 
- **`cpuQuotaPercent`** honesty; **`cpuThreadCount`** honesty. 

### §5.1 RV32IMA vs RV64 — **DIPILIH minimal consistency, SEBAGIAN**

**Dipilih opsi audit "konsistenkan" (minimal), BUKAN implementasi RV64.** 

- **Koreksi ketepatan inti:** `FdtTargetArch.RISCV64` **tidak lagi** emit `rv64ima`+`mmu-type=sv39`+`kernovm,rv64`+`KernoVM RV64`. Kedua `RISCV64`/`RISCV32` kini emit **`riscv,isa=rv32ima`, `mmu-type=riscv,none`, `kernovm,rv32ima`, `KernoVM RV32IMA M-Mode No-MMU`, `riscv-minimal-nommu`**. Konstanta `RISCV64` dipertahankan nama untuk kompatibilitas. FDT tidak lagi **berbohong ke kernel** bahwa core RV64+Sv39. 
- **Honesty string:** notifikasi/KDoc/About/README/docs "RV64" eksekusi → **RV32IMA M-Mode No-MMU**; label profil `riscv64` dinyatakan kompatibel/legacy. 
- **RESIDUAL (tidak diklaim selesai total):** skema DB `VmProfile.ARCH_RISCV64="riscv64"` default + `MIGRATION_3_4` `'riscv64'` + `ArchitectureValidator` target `riscv64` (menolak RV32!) + **Store Alpine RV64** (riscv64 tidak bisa boot di core RV32IMA) + seed `"RV64 Diagnostik"`/`"Alpine RV64 Workstation"` + nama `Alpine RV64` **tetap**. Membuat ini konsisten penuh (rename skema `riscv32`, menulis ulang validator, migrasi, menghapus katalog RV64) **atau implementasi RV64** adalah keputusan produk + migrasi besar; `docs/SUPPORTED_GUESTS.md` sudah jujur. **Tidak** diklaim total. 
- **Catalog `DistroPresetCatalog`** Alpine RV64 + `StoreCatalog` tidak diubah. 

### Temuan Rendah/Info yang **tidak** dikerjakan (dokumentasi honest)

- **§5.11 ArchitectureValidator:** "raw binary non-RISC-V diterima", gzip/tar scan 64+512 bukan penuh — **tidak** diubah (rekomendasi). 
- **§5.12 ejectIso:** FDT rebuilt tapi guest tak re-read/reset; doc tidak overclaim sekarang — **tidak** mengubah semantik eject (test eksisting); rekomendasi reboot-to-apply. 
- **§5.7** residual (di atas); **K-8** selesai (`runCatchingSafe`); **§5.1** minimal; **§5.11/§5.12** rekomendasi.  
- **K-1 rotasi & git history** (di atas). 
- **§5.15/§5.16/§5.17/§5.18** Info: tetap. **Fuzzing/Android instrumented/`assembleRelease` full CI** tidak dijalankan (tidak ada device/emulator; `assembleRelease` lokal OK). 

**Kesimpulan:** semua temuan konkret **K-1(parsial)..K-11**, **§5.2–5.6, 5.9, 5.10, 5.13, 5.14**, **§5.8 honesty**, **K-8(catch Throwable+OOM)**, **§5.1 koreksi FDT+honesty**, **§5.7 privilege** diperbaiki; test **203 hijau**; build debug+release OK; sisa eksplisit di atas.
