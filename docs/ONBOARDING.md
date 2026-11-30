# First-run guide

KernoVM expects the user to understand three separate things:

1. **Image** — an ISO, disk image, rootfs archive, kernel, or device tree.
   Images are imported or downloaded from the Store.
2. **VM profile** — a saved configuration that attaches images to VirtIO
   slots, sets CPU/RAM, and selects the architecture profile.
3. **Session** — a running VM. The ongoing notification controls the
   foreground service and provides the way back to the console.

## Recommended first session
1. Open **Store** and choose the Alpine RV64 ISO plus, if a persistent disk is
   wanted, the Alpine RV64 rootfs entry.
2. Let the download finish. The Store card shows the expected SHA-256 prefix
   and the label "verified on download"; KernoVM verifies the digest before
   the extracted artifact is accepted.
3. Create a VM profile with the ISO attached read-only as `/dev/vda` and the
   writable target disk as `/dev/vdb`.
4. Start the session, wait for the RISC-V console, then install or log in.
5. When installation is complete, use **Eject ISO / Switch Primary Disk** so
   `/dev/vdb` becomes the primary boot disk.

## Troubleshooting
- If an image is rejected, check `docs/SUPPORTED_GUESTS.md` before retrying.
- If a store download fails verification, do not bypass the check; re-download
  from the official mirror.
- If the VM starts but the console stays blank, confirm that the selected
  profile is RV64 and that the media is a RISC-V image rather than an x86 or
  ARM image.
