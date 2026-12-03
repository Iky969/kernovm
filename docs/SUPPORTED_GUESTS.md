# Supported guests and architecture boundary

KernoVM is a RISC-V emulator, not a general-purpose x86 PC emulator. The
bundled execution core is **RV32IMA M-Mode No-MMU**, and the built-in
diagnostic ROM uses RV32IMA. The profile schema uses `riscv64` / `riscv32`;
the `riscv64` value is a **legacy label kept for DB compatibility and does not
imply RV64 hardware** — generated FDT advertises `riscv,isa=rv32ima` and
`mmu-type=riscv,none`.

## Expected to work
- RV32IMA-compatible M-Mode No-MMU RISC-V kernels and bare-metal images that
  pass `ArchitectureValidator`.
- The built-in RV32IMA diagnostic ROM, which is an offline built-in item and is
  explicitly allowed by the validator.

## Known catalog entries that cannot boot on this core
- The Store still lists **Alpine RV64** (`riscv64` minirootfs) and **Alpine
  Linux Standard RV64 (ISO)** (`StoreCatalog`); these target RV64 hardware and
  **cannot boot on the RV32IMA core**. They may pass an architecture check but
  are not expected to boot.

## Rejected by policy
- Non-RISC-V images, including x86_64/amd64, ARM64/AArch64, ARMv7, PowerPC,
  s390x, MIPS, and LoongArch tokens or binary headers.
- PC `bzImage` kernels and PC BIOS El Torito ISO payloads.
- RV32 images when the selected VM profile is RV64.
- HTML/XML/JSON error pages that were downloaded instead of real images.

## Important expectations
- A successful architecture check means the image is *eligible*, not that the
  guest is guaranteed to boot. Kernel/FDT compatibility, disk layout, and
  userspace configuration still matter.
- Proprietary desktop operating systems are not distributed by this project.
  Users must supply their own legally licensed media, and compatibility is not
  promised.
- Emulation on a phone is slower than native execution. Performance depends on
  the host device and guest workload.

## Where this is enforced
- `app/src/main/java/com/example/data/ArchitectureValidator.kt` checks
  metadata, ELF/PE/kernel headers, ISO El Torito data, gzip/tar archives, and
  device-tree blobs.
- `app/src/main/java/com/example/data/StoreCatalog.kt` records the expected
  SHA-256 digest for downloadable entries.
- `app/src/main/java/com/example/data/ImageRepository.kt` performs streaming
  SHA-256 verification whenever an expected digest is available.
