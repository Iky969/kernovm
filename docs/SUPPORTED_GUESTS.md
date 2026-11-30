# Supported guests and architecture boundary

KernoVM is a RISC-V emulator, not a general-purpose x86 PC emulator. The
current profile schema targets RV64 (`riscv64`), while the bundled execution
core and built-in diagnostic ROM use RV32IMA.

## Expected to work
- RV64 Linux installer ISO images, currently represented by the Alpine Linux
  Standard RV64 ISO entry in `StoreCatalog`.
- RV64 root filesystem archives, currently represented by the Alpine RV64
  minirootfs entry.
- RV64 Linux kernel images and RISC-V EFI binaries that pass
  `ArchitectureValidator`.
- The built-in RV32IMA diagnostic ROM, which is an offline built-in item and is
  explicitly allowed by the validator.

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
