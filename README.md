# RimiWire Send

**Share Anything. Anywhere. No Internet Required.**

RimiWire Send is an offline-first native Android file-sharing app built with Kotlin, Jetpack Compose, Material 3, Room, DataStore, CameraX, ZXing, and an embedded Ktor CIO local web server.

## Key Capabilities
- **Local Wi-Fi (NSD / mDNS)** automatic peer discovery & advertising.
- **Wi-Fi Direct (`WifiP2pManager`)** peer-to-peer discovery & group connections.
- **Local-Only Hotspot** user-assisted offline hotspot workflow with manual settings guidance.
- **QR Code Pairing** with short-lived one-time tokens, expiration enforcement, and CameraX + ZXing scanning.
- **End-to-End Encrypted Transfers** using ephemeral ECDH P-256 key agreement, per-session AES-256-GCM 64 KB chunk framing, explicit receiver confirmation with 6-digit SAS code, and SHA-256 checksum verification.
- **Group Sharing** sending independently encrypted streams to multiple recipients with configurable concurrency.
- **Web Share Mode** powered by an embedded **Ktor CIO** HTTP + WebSocket server bound strictly to your local LAN interface with token auth, optional 4-digit PIN lock, and explicit browser approval.
- **Built-in File Manager & Room Transfer History** with zero broad storage permissions (uses Android Photo Picker + SAF + app-scoped received storage), in-app video preview, and share menu text/link support.
- **Quick Actions & Feedback** including Quick Settings Tile, Home screen widget, Quick-Send trusted devices strip, haptic/sound transfer feedback, and in-app GitHub Releases updater with changelog viewer.
- **Dark, Light, and System Default** Material 3 themes.

## Architecture
- `core/` — Errors, FileUtils (sanitization, confinement, SHA-256), NetworkUtils, SecurityUtils, PermissionHelper, Logger.
- `domain/` — Business models, repository interfaces, `ConnectionAdapter` contract, `RetryPolicy`.
- `data/` — Room database (`TransferEntity`, `TransferFileEntity`, `DeviceEntity`, `SessionEntity`, `GroupEntity`, `GroupMemberEntity`), DAOs, DataStore preferences, repository implementations.
- `connection/` — `LocalWifiConnectionAdapter`, `WiFiDirectConnectionAdapter`, `HotspotConnectionAdapter`, `ConnectionOrchestrator`, `DeviceDiscoveryManager`, `ConnectionSessionManager`.
- `transfer/` — `TransferProtocol`, `TransferEngine`, `TransferForegroundService`.
- `pairing/` — `QrCodeUtils` (ZXing generate/decode & payload validation).
- `webshare/` — `WebShareServer` (embedded Ktor CIO + WebSockets).
- `filemanager/` — `LocalFileRepository`.
- `update/` — `AppUpdateManager` (GitHub Releases updater, rate-limit redirect fallback, APK auto-cleanup, release changelog fetcher).
- `widget/` — Quick Settings Tile and Home screen quick-actions widget.
- `ui/` — Material 3 Compose screens, shared components, navigation, and `ShareDropViewModel` (internal class name preserved for code continuity).

## Security Notes
- No cloud uploads, backend servers, accounts, or analytics SDKs.
- Ephemeral session keys — no permanent secrets embedded in QR codes.
- Received APKs and files are never auto-executed or auto-installed.
- Web Share uploads enforce size limits, token validation, explicit receiver approval, filename sanitization, and directory confinement.
