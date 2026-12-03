# KernoVM 🐧⚙️

Pure-Kotlin RISC-V Linux Virtual Machine Emulator for Android, built with Jetpack Compose, Room, and Material 3. The execution core is **RV32IMA M-Mode No-MMU**; a legacy `riscv64` profile label is kept for DB compatibility but does not imply RV64 hardware; FDT advertises `riscv,isa=rv32ima`, `mmu-type=riscv,none`.

---

## 🌟 Overview

**KernoVM** is a lightweight, pure-Kotlin emulator designed to configure RISC-V virtual machine profiles (profile schema `riscv64` / `riscv32`; `riscv64` is a legacy DB-compatibility label, not RV64 hardware), attach dual-drive VirtIO Block devices (`/dev/vda` installer ISO RO and `/dev/vdb` writable Target Disk RW with deterministic `bootindex` FDT ordering), and run No-MMU **RV32IMA M-Mode** RISC-V kernels and bare-metal binaries directly on Android devices.

* **Architecture Target & Validation**: profile schema `riscv64` / `riscv32` (`riscv64` is a legacy DB-compatibility label; it does not imply RV64 hardware); generated FDT (`DeviceTreeBuilder`) advertises `riscv,isa=rv32ima` and `mmu-type=riscv,none` for the **RV32IMA M-Mode No-MMU** core; strict `ArchitectureValidator` filtering (rejecting non-RISC-V binaries and ISOs).
* **Dual-Drive VirtIO-MMIO v2 Storage**:
  * Slot 0 (`/dev/vda` @ `0x10001000`, read-only installer ISO).
  * Slot 1 (`/dev/vdb` @ `0x10003000`, read-write Virtual Disk Target).
  * Native **Eject ISO / Switch Primary Disk** button cleanly detaches `/dev/vda` and promotes `/dev/vdb` (`bootindex = 0`).
* **Peripherals**:
  * UART 8250 / 16550A serial console at `0x10000000`.
  * CLINT (Core Local Interruptor) timer and software interrupt at `0x11000000`.
  * SYSCON power control (`0x5555` poweroff / `0x7777` reboot) at `0x11100000`.
  * VirtIO-Net (`0x10002000`) & Simple Framebuffer display.
* **WFI parking**: when the guest executes `wfi`, the hart parks on a wake signal until an interrupt (CLINT timer, UART RX, VirtIO) arrives or the VM is powered off; it does not busy-spin.
* **Store & Storage**: Storage Access Framework (SAF) import plus direct official downloads. Note: catalog entries labeled **Alpine RV64** (`riscv64` minirootfs) and **Alpine Linux Standard RV64 (ISO)** target RV64 hardware and **cannot boot on this RV32IMA core**; see [docs/SUPPORTED_GUESTS.md](docs/SUPPORTED_GUESTS.md).

---

## 📚 Documentation

- [First-run guide](docs/ONBOARDING.md) — image / VM / session model and a recommended first boot.
- [Supported guests](docs/SUPPORTED_GUESTS.md) — architecture boundary, accepted and rejected images, and the code that enforces them.
- [Public reference findings](docs/REFERENCE_FINDINGS.md) — cited, non-source research on comparable Android Linux/VM apps and how it maps to KernoVM.
- [Release signing notes](docs/RELEASE_SIGNING.md) — keystores are NOT committed; signing via env/secrets; see RELEASE_SIGNING.

---

## 🛠️ Project Origin & Licensing

* **Origin**: Original work by the KernoVM project; no AI scaffolding tool is required to build or run it.
* **License**: This project is licensed under the [Apache License, Version 2.0](LICENSE).

### Attributions & Third-Party Credits
* **mini-rv32ima**: Hardware memory layout conventions and RV32IMA architectural concepts are inspired by [mini-rv32ima](https://github.com/cnlohr/mini-rv32ima) by Charles Lohr (licensed under the MIT License).
* **Fonts**: Bundled font assets (`JetBrains Mono` and `IBM Plex Sans`) are licensed under the SIL Open Font License (OFL 1.1).
* **Full Notices**: See [NOTICE](NOTICE) and [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md) for complete third-party license texts and library attributions.

---

## 🚀 Building & Testing

### Local Build (with Android SDK & JDK 21 / 17)
```bash
./gradlew assembleDebug
```

### Automated CI / CD
This repository uses semantic versioning starting from **v0.1.0**. The GitHub Actions workflow (`.github/workflows/build-release.yml`) runs unit tests and builds Debug/Release APKs on `main`, and automatically publishes versioned GitHub Releases whenever a `v*` SemVer tag (e.g. `v0.1.0`) is pushed.
