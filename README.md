# KernoVM

**KernoVM** is a pure-Kotlin, single-hart **RISC-V (RV32IMA + Zicsr + Zifencei, M-Mode, No-MMU)** virtual machine emulator for Android, built with **Jetpack Compose**, **Material 3**, and **Room**. No native code, no JNI, no root.

---

## Overview

KernoVM emulates a compact RV32IMA machine in pure Kotlin on Android (`minSdk 24`, `targetSdk 36`, JDK 11; CI JDK 21). It runs bare-metal RV32 No-MMU binaries and, where compatible, No-MMU RISC-V kernels; it is **not** an RV64, S-mode, or MMU machine. The built-in **`KernoVM RV32IMA Diagnostic ROM`** (hand-assembled RV32IMA, UART/`misa`/FDT/CLINT/WFI/SYSCON shell) boots fully offline with no image download.

- **Architecture**: single-hart **RV32IMA M-Mode No-MMU** core (`misa = 0x40001101`); profile schema labels `riscv64`/`riscv32` are compatibility names and **do not imply RV64 hardware**; generated FDT advertises `riscv,isa=rv32ima`, `mmu-type=riscv,none`. Honest boundaries in `docs/SUPPORTED_GUESTS.md`.
- **Deterministic FDT v17** (`memory@80000000`, `/chosen`, `ns16550a`, `riscv,clint0`, `syscon-poweroff/reboot`, `simple-framebuffer`, reserved-memory) or custom `.dtb`.
- **Hardware map**: RAM `0x80000000`; UART 8250/16550A `@0x10000000`; CLINT `@0x11000000`; SYSCON `@0x11100000` (`0x5555` poweroff / `0x7777` reboot).
- **Dual-drive VirtIO-MMIO v2 block**: `/dev/vda` read-only `@0x10001000`, `/dev/vdb` read-write `@0x10003000`, deterministic `bootindex`, native **Eject ISO / Switch Primary Disk**; VirtIO-net `@0x10002000`; simple framebuffer.
- **Serial console**: VT100/ANSI `AnsiTerminalBuffer`, UTF-8, scrollback, themes; Ctrl/Alt sticky; input.
- **Single active VM** runtime; pause/resume/reset/stop; **WFI parking** (no busy-spin); frozen virtual CLINT across pause; per-VM **CPU quota 10-100%** duty-cycle; `cpuThreadCount` single-hart + I/O; thread priority; `clockMhz`; OOM recovery; foreground service; auto-pause.
- **Storage**: Room `kernovm_local.db` **v5**, explicit migrations, **no destructive wipe**, `exportSchema`, `app/schemas`; `VmProfile`, `LocalImage`, per-VM quota.
- **Image pipeline**: SAF import; **HTTPS-only** + **SHA-256** + `followSslRedirects=false` + redirect re-validation; zip-slip + `max` + `.part` + cleanup; `ArchitectureValidator` (reject non-RISC-V; raw RV32 flat supported; eligible != guaranteed to boot); `FdtInspector`; `readImageBytes` cap; safe `deleteImage` (canonical path under app storage); honest `sha256="n/a"` for empty disk; optional **Store catalog**.
- **Update checker**: GitHub Releases, **https** `.apk`, bounded body, safe URL filtering, `CATEGORY_BROWSABLE`, `openBrowserUrl` https-only; honest version `0.1.0`.

## Security

- Pure Kotlin, **no JNI/native**, **no host networking** from guest, **no exported components** except launcher; `PendingIntent` immutable; `ForegroundService` `specialUse` not exported.
- **No committed keystores**; `allowBackup=false` + exclusions; `isMinifyEnabled=true`; **K-1..K-11** hardening (see `AUDIT.md`, `docs/RELEASE_SIGNING.md`).
- `catch (Exception)` + explicit `OutOfMemoryError` + `CancellationException`; **`com.example.runCatchingSafe`**; safe parsing.
- CI: `permissions:{}`, minimal `contents`, shell-injection-safe `env` + validation + `printf`, **SHA-pinned actions**, secrets-based signing, no `.env`, no generated public keystore.
- **Signing**: keystore **not committed**; `KEYSTORE_PATH` + `STORE_PASSWORD`/`KEY_ALIAS`/`KEY_PASSWORD`; unsigned fallback; `docs/RELEASE_SIGNING.md`.

## Licensing

Licensed under the **Apache License, Version 2.0**. Permissive only. Third-party **MIT** (mini-rv32ima inspiration; `DiagnosticMonitorRom` hand-assembled, not copied), **SIL OFL 1.1** fonts (JetBrains Mono, IBM Plex Sans), **Apache-2.0** (AndroidX/Jetpack/Compose/Room, Kotlin, KotlinX Coroutines, OkHttp); test-only EPL-1.0/MIT/Apache-2.0. See `LICENSE`, `NOTICE`, `THIRD_PARTY_LICENSES.md`, `docs/LICENSE_COMPLIANCE.md`, and packaged `app/src/main/assets/licenses/`. No Google services, Gemini, Firebase, or AI-Studio scaffolding.

## Documentation

- [Supported guests](docs/SUPPORTED_GUESTS.md)
- [Onboarding](docs/ONBOARDING.md)
- [Release signing](docs/RELEASE_SIGNING.md)
- [License compliance](docs/LICENSE_COMPLIANCE.md)
- [Public reference findings](docs/REFERENCE_FINDINGS.md)
- [Audit report](AUDIT.md)

## Build & Test

Requires Android SDK, JDK 21 (or 17).

```bash
./gradlew testDebugUnitTest --no-daemon   # 203 tests
./gradlew assembleDebug
./gradlew assembleRelease                 # R8; signing via env secrets (optional)
```

Signed release:

```bash
KEYSTORE_PATH=/secure/kernovm-upload.jks \
STORE_PASSWORD=... KEY_ALIAS=upload KEY_PASSWORD=... \
./gradlew assembleRelease
```

## Project Origin

Original work by the KernoVM project. No AI scaffolding tool is required. **mini-rv32ima** (C. Lohr, MIT) hardware-map/RV32IMA concepts are inspired; implementation is from scratch. Fonts **JetBrains Mono** + **IBM Plex Sans** (SIL OFL 1.1). Licensed under the **Apache License, Version 2.0**; see `LICENSE`, `NOTICE`, `THIRD_PARTY_LICENSES.md`.

## Repository

`https://github.com/Iky969/kernovm`
