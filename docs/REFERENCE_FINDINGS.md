# Public reference findings for KernoVM

This document records public, non-source research on three comparable Android
apps: Vectras VM, Complete Linux Installer, and UserLAnd. Only Google Play
listings, official websites/docs/changelogs, and publicly visible review text
were used. No APK, decompilation, reverse engineering, manifest, source code,
or REA analysis was performed on those apps.

## 1. Vectras VM
- The published support boundary is ARM64 Android hosts running x86_64 guests on Android 11+, with a bundled QEMU x86_64 runtime; ARM64, Raspberry Pi, and PowerPC guest images are explicitly rejected.[4][9][10]
- Its docs acknowledge that ARM64 TCG emulation will not match native or hardware-assisted virtualization, which is a useful honesty model for KernoVM's performance documentation.[8]
- The user flow separates a guided ROM Store path from manual ISO/disk creation and CVBI import, and the latter are Premium features.[12][13][14]
- Free/Premium differences are published as a table covering ISO creation, CVBI import, ads, and picture-in-picture.[11]
- Free sessions have a timer with a five-minute grace period, while per-ROM limits are server-side rather than one universal number.[11][14]
- Permission purposes and data handling are described plainly: VM-image storage, guest/store networking, foreground service for execution, no mandatory account, no VM disk upload, and locally reviewable crash reports.[5][9]
- Public review text is dominated by complaints about paywalls, ads, session timers, USB passthrough, and guests that fail to boot; those are user reports, not technical proof, but they highlight the cost of unclear limits and first-boot failures.[20]

## 2. Complete Linux Installer
- The listing advertises seven versioned distributions—Ubuntu 26.04 LTS, Debian 13, Fedora 45, Alpine 3.24, Arch Linux ARM, Kali CLI, and Void—with SHA-256 verification on rootfs downloads.[19][16]
- Onboarding includes a first-launch welcome guide, a Distro Wizard, and one-tap XFCE installation without a separate VNC app.[3][19]
- The runtime model is rootless PRoot containers, optional `/sdcard` bind mounts, and localhost-by-default service binding unless password-protected LAN access is enabled.[19][16]
- Operational polish includes multi-tab terminals, a cross-package-manager Software Center, RAM/storage/port monitoring, and one-tap `.tar.gz` backup/restore.[19][3]
- Privacy and data-safety text states that no personal data is collected or monetized and that operation stays local in the app sandbox.[17][19]
- A recent changelog fixes Ubuntu 26.04 upgrade errors affecting core shell commands, matching a reviewer complaint about failed installs leaving a broken terminal with no clear error.[19]
- Only three written reviews were publicly visible, so recurring-theme language should be treated as a small sample.[19]

## 3. UserLAnd
- The UI separates Apps, Sessions, and Filesystems; multiple filesystems can coexist and execution mode is selected per filesystem.[27]
- Three backends are explained openly: free proot, paid AVF/pKVM VM sessions with a full kernel on Android 14+ ARM64 devices, and QEMU full emulation for devices without AVF.[1][25][29]
- Six official distros are listed, and first-run setup asks Terminal or Graphical, a 6–8 character VNC password, then downloads a filesystem over Wi-Fi because the first setup takes minutes.[25][27]
- VM filesystems use 32 GB sparse ext4 images, and file sharing into the VM is opt-in; leaving it unticked seals the VM off from user files.[1][29]
- Pricing is explicit: the core app is free, Pro is optional, and Pro adds full-kernel VM sessions, LXDE/XFCE, audio, `/sdcard` access, and backup/restore.[25][29]
- Reviewers praise low-friction Linux access but report copy/paste and UTF regressions; the developer replied in the same thread that an update fixed paste.[21]
- Only three review cards were visible, so the same small-sample caveat applies.[21]

## Recommended application to KernoVM
1. Publish a short architecture/boundary page stating exactly which guests are expected to boot, which images are rejected, and what performance to expect.[9][10][8]
2. A first-run guide now explains download → SHA-256 verification → extraction, and the Store card publishes the expected digest prefix with a "verified on download" label. KernoVM already had strict streaming SHA-256 checks in `ImageRepository`; this change exposes them to users.[3][16]
3. Make the existing Image / VM / Session concepts explicit in UI language, following UserLAnd's three-tab clarity.[27]
4. If limits or paid tiers are introduced later, publish a comparison table and timer rules instead of relying on in-app discovery.[11][14][20]
5. Document each permission purpose and keep network services localhost by default unless the user opts into LAN access.[19][16][5]
6. Surface install/export progress and failures clearly; add backup/restore and lightweight RAM/storage/port gauges over time.[19][3]
7. Keep release signing material out of git and supply it via environment variables / repository secrets; keystores are NOT committed and no `android` default password exists. See `docs/RELEASE_SIGNING.md`. This recommendation comes from local audit, not from the referenced apps.

## Sources

[1] https://blog.userland.tech/2026/09/actual-virtual-machines-come-to-android.html
[3] https://f-droid.org/packages/com.devwithzachary.completelinuxinstaller
[4] https://getvectras.com
[5] https://getvectras.com/privacy
[8] https://getvectras.vercel.app/docs
[9] https://getvectras.vercel.app/docs?page=getting-started/requirements
[10] https://getvectras.vercel.app/docs?page=reference/runtime
[11] https://getvectras.vercel.app/docs?page=settings/free-premium
[12] https://getvectras.vercel.app/docs?page=virtual-machines/create
[13] https://getvectras.vercel.app/docs?page=virtual-machines/import-cvbi
[14] https://getvectras.vercel.app/docs?page=virtual-machines/rom-store
[16] https://linuxonandroid.com
[17] https://linuxonandroid.com/privacy.html
[19] https://play.google.com/store/apps/details?id=com.devwithzachary.completelinuxinstaller
[20] https://play.google.com/store/apps/details?id=com.vectrasllc.vm&hl=en
[21] https://play.google.com/store/apps/details?id=tech.ula&hl=en_US
[25] https://userland.tech/faq
[27] https://userland.tech/linux/how-to-run-linux-on-android
[29] https://userland.tech/linux/virtual-machine-on-android
