# PROJECT: ShareDrop – Production-Ready Offline File Sharing Android App

Act as a Senior Android Engineer, Kotlin Developer, Software Architect, UI/UX Designer, and Android Networking Specialist.

Build a complete, production-quality native Android application named **ShareDrop**.

## 1. PRODUCT OVERVIEW

ShareDrop is a premium offline-first Android file-sharing application that allows users to transfer files between Android devices without requiring internet access, cloud storage, accounts, or a backend server.

Tagline: "Share Anything. Anywhere. No Internet Required."

The application must support:

- Android-to-Android file sharing.
- One-to-one file transfers.
- Group file sharing.
- Wi-Fi Direct connections.
- Local Wi-Fi network connections.
- User-assisted local hotspot connections.
- QR code device pairing.
- Browser-based Web Share Mode.
- Secure encrypted file transfers.
- Built-in file manager.
- Transfer history.
- Automatic connection recovery.

This must be a REAL functional Android application, not a UI prototype or simulated application.

## 2. TECHNOLOGY STACK

Use:

- Language: Kotlin
- Platform: Native Android
- UI: Jetpack Compose
- Design: Material 3
- Architecture: Clean Architecture + MVVM
- Dependency Injection: Hilt
- Database: Room
- Preferences: DataStore
- Async Operations: Kotlin Coroutines and Flow
- Navigation: Navigation Compose
- QR Code: ZXing
- Local HTTP Server: Ktor
- Networking: Native Android networking APIs and Kotlin-compatible networking libraries
- File Access: Android Storage Access Framework
- Background Operations: Foreground Service where required
- Build System: Gradle Kotlin DSL

Use stable, mutually compatible dependency versions. Centralize dependencies using a Version Catalog.

No external backend, Firebase, Supabase, cloud database, or mandatory online service.

## 3. APPLICATION ARCHITECTURE

Implement modular Clean Architecture with these layers:

### Presentation Layer
- Jetpack Compose screens.
- Reusable UI components.
- ViewModels.
- UI state management.
- Navigation.

### Domain Layer
- Business models.
- Repository interfaces.
- Use cases.
- Transfer rules.
- Connection management contracts.

### Data Layer
- Room database.
- DAOs.
- Local repositories.
- DataStore preferences.
- File metadata management.

### Core Layer
- Permission handling.
- Error handling.
- Logging.
- Network utilities.
- Security utilities.
- File utilities.

### Connection Layer
Create independent adapters:

- WiFiDirectConnectionAdapter
- LocalWifiConnectionAdapter
- HotspotConnectionAdapter
- ConnectionOrchestrator
- DeviceDiscoveryManager
- ConnectionSessionManager

Every adapter must implement a common connection interface.

The application must detect supported connection methods and select an available method without assuming every Android device supports identical networking capabilities.

## 4. HOME SCREEN

Create a premium dashboard containing:

- ShareDrop logo and branding.
- Settings button.
- Large Send Files button.
- Large Receive Files button.
- Nearby Devices section.
- Quick file categories.
- Recent Transfers.
- Storage information.
- Web Share shortcut.
- Group Sharing shortcut.

The UI must be clean, modern, responsive, and intuitive.

## 5. FILE SELECTION SYSTEM

Implement a fully functional file selection system.

Categories:

- Photos.
- Videos.
- Audio.
- Documents.
- APK files.
- ZIP and archive files.
- Other files.

Features:

- Multiple file selection.
- Select all.
- Search.
- Sorting by name, date, and size.
- Selected file count.
- Total selected file size.
- File preview where supported.
- Folder selection where supported.
- Cancel selection.

Use Android Storage Access Framework and ContentResolver correctly.

Do not depend on hardcoded file paths.

## 6. DEVICE DISCOVERY AND CONNECTION

Implement three connection methods.

### A. Wi-Fi Direct
Use Android WifiP2pManager.

Implement:

- Peer discovery.
- Device listing.
- Connection requests.
- Connection status monitoring.
- Group owner handling.
- Connection cleanup.

### B. Local Wi-Fi
Use Android Network Service Discovery (NSD).

Implement:

- Service registration.
- Service discovery.
- Device identification.
- Local socket communication.
- Connection verification.

### C. Hotspot
Implement supported user-assisted local hotspot workflows using Android networking APIs.

Use LocalOnlyHotspot where supported.

Do not assume applications can silently enable or control system hotspots.

Provide clear user instructions when manual system settings are required.

### Connection Management

Build a unified connection manager.

Prioritize available and reliable connection methods.

Provide:

- Connection status.
- Retry.
- Disconnect.
- Connection timeout.
- Device compatibility checks.
- Error reporting.

## 7. QR CODE PAIRING

Implement actual QR code generation and scanning.

QR payload should contain only the necessary temporary connection information.

Include:

- Temporary session identifier.
- Connection endpoint information.
- Expiration timestamp.
- One-time pairing token.
- Protocol version.

Never include permanent private keys or reusable authentication secrets in QR codes.

Pairing must require receiver confirmation.

Validate all QR payloads before accepting connections.

## 8. SECURE FILE TRANSFER ENGINE

Build a real file transfer engine.

Requirements:

- Encrypted transport.
- Authenticated device sessions.
- File metadata exchange.
- Chunk-based streaming.
- Streaming file writes.
- SHA-256 checksum verification.
- Transfer progress tracking.
- Cancellation.
- Retry support.
- Proper resource cleanup.
- File integrity verification.

Use TLS 1.3 where supported with properly authenticated sessions.

Do not disable certificate verification or use insecure trust-all configurations.

Avoid loading entire large files into memory.

Transfer files using bounded buffers and streaming APIs.

Support large files without unnecessary memory consumption.

### Transfer UI

Display:

- File name.
- File size.
- Transferred size.
- Percentage.
- Transfer speed.
- Estimated remaining time.
- Current status.

Implement accurate progress calculations.

Support pause and resume only where the transfer protocol can safely resume from verified offsets. Otherwise provide a safe restart mechanism.

## 9. GROUP SHARING

Implement multi-device transfer functionality.

Features:

- Discover multiple devices.
- Select multiple recipients.
- Individual recipient status.
- Independent transfer sessions.
- Overall group progress.
- Retry failed recipients.
- Cancel individual transfers.
- Cancel all transfers.

One device disconnecting must not interrupt unrelated transfers.

Use configurable concurrency limits.

Do not use a single shared encryption session across unrelated recipient devices.

## 10. WEB SHARE MODE

Build an embedded local web server.

Use Ktor.

Features:

- Start local sharing session.
- Generate temporary URL.
- Generate QR code.
- Browser-based pairing.
- Upload files from browser to Android.
- Download files from Android to browser.
- Transfer progress.
- WebSocket-based status updates.
- Session expiration.
- Explicit receiver approval.
- Secure session authentication.

The browser and Android device must be on a reachable local network.

Bind the server only to the required local network interface.

Do not expose an unauthenticated file server.

Implement upload size limits, file validation, safe filenames, request validation, and proper session cleanup.

Provide clear connection instructions.

## 11. FILE MANAGER

Create a built-in file manager.

Features:

- Internal storage browsing where permitted.
- Received files.
- Photos.
- Videos.
- Audio.
- Documents.
- APK files.
- ZIP files.
- Recent files.
- Search.
- Sorting.
- Rename.
- Delete.
- Share.
- File information.
- File preview where supported.

Use Storage Access Framework and proper URI handling.

## 12. TRANSFER HISTORY

Use Room Database.

Store:

- Transfer ID.
- File name.
- File size.
- File type.
- Sender or receiver.
- Device name.
- Transfer direction.
- Connection method.
- Transfer status.
- Timestamp.
- Completed timestamp.
- Error information when applicable.

Implement:

- History list.
- Search.
- Filter.
- Sort.
- Completed transfers.
- Failed transfers.
- Cancelled transfers.
- Clear history.

Do not store sensitive authentication secrets in transfer history.

## 13. AUTO RECONNECT

Implement safe automatic reconnection.

Requirements:

- Monitor connection state.
- Detect unexpected disconnects.
- Retry using bounded exponential backoff.
- Revalidate device identity.
- Reauthenticate sessions.
- Restore eligible transfer state.
- Verify existing partial data before resuming.
- Stop retrying after a configurable limit.

Never automatically accept a new unknown device.

Respect Android background execution restrictions.

## 14. SECURITY AND PRIVACY

Implement:

- Authenticated encrypted communication.
- Short-lived pairing tokens.
- Session expiration.
- Device confirmation.
- Input validation.
- Secure temporary file handling.
- File checksum verification.
- No automatic execution of received files.
- No automatic installation of received APKs.
- Safe file naming.
- Protection against path traversal.
- Web server access control.
- Secure storage of required cryptographic material.
- No unnecessary permissions.

No cloud uploads.

No tracking SDKs.

No mandatory account registration.

## 15. DATABASE

Use Room with separate entities:

- TransferEntity
- TransferFileEntity
- DeviceEntity
- SessionEntity
- GroupEntity
- GroupMemberEntity

Implement:

- DAOs.
- Database migrations.
- Repository implementations.
- Flow-based observation.
- Proper indexes.
- Referential integrity.

Use DataStore for user preferences.

## 16. UI/UX DESIGN

Design a premium Android experience.

Design language:

- Material 3.
- Modern cards.
- Rounded corners.
- Smooth transitions.
- Consistent iconography.
- Clean typography.
- Responsive layouts.
- Accessible controls.

Support:

- Dark Theme.
- Light Theme.
- System Default Theme.

Suggested colors:

Dark:
- Background: #0B1020
- Surface: #151D30
- Primary: #4385FF
- Text: #F5F7FF

Light:
- Background: #F6F8FC
- Surface: #FFFFFF
- Primary: #2867E8
- Text: #172033

Bottom Navigation:

1. Home
2. History
3. Files
4. Settings

Create the following screens:

- Splash Screen.
- Onboarding.
- Home Dashboard.
- Send Files.
- Receive Files.
- File Selection.
- Nearby Device Discovery.
- QR Scanner.
- QR Display.
- Device Pairing Confirmation.
- Transfer Progress.
- Transfer Completed.
- Transfer Failed.
- Group Sharing.
- Web Share.
- File Manager.
- Transfer History.
- Transfer Details.
- Settings.
- About ShareDrop.

## 17. SETTINGS

Include:

- Theme Selection.
- Device Name.
- Default Download Folder.
- Auto Accept option for explicitly trusted devices, disabled by default.
- Transfer Notifications.
- Auto Reconnect.
- Maximum Concurrent Transfers.
- Web Share Session Timeout.
- Clear Transfer History.
- Privacy Information.
- About App.
- App Version.

## 18. PERMISSIONS

Request permissions only when required.

Handle Android version differences.

Implement:

- Nearby Wi-Fi permission where required.
- Network state access.
- Wi-Fi state access.
- Notification permission where required.
- Foreground service permissions where required.
- Location permission only for applicable older Android discovery requirements.
- SAF-based file access.

Never request unnecessary broad storage access.

Explain why each permission is needed before requesting it.

## 19. ERROR HANDLING

Create centralized error handling.

Handle:

- No nearby devices.
- Wi-Fi unavailable.
- Unsupported connection method.
- Connection timeout.
- Pairing failure.
- Invalid QR code.
- Receiver rejection.
- Insufficient storage.
- File permission denied.
- File read failure.
- Network interruption.
- Checksum mismatch.
- Transfer cancellation.
- Browser connection failure.

Display understandable error messages and actionable recovery options.

## 20. TESTING

Implement unit tests for:

- Transfer state management.
- File metadata.
- Checksum verification.
- Connection selection.
- QR payload validation.
- Database operations.
- Retry logic.

Implement Android integration tests for:

- File selection.
- Pairing.
- Local Wi-Fi transfers.
- Wi-Fi Direct.
- Web Share.
- Group sharing.
- Background transfer behavior.

Test on different Android versions and multiple device manufacturers.

## 21. PROJECT STRUCTURE

Use a clean modular package structure:

com.sharedrop.app

core/
data/
domain/
connection/
transfer/
pairing/
webshare/
filemanager/
history/
navigation/
ui/

Keep networking, business logic, database operations, and UI separate.

Avoid giant Activity classes and monolithic ViewModels.

Use dependency injection properly.

## 22. DEVELOPMENT INSTRUCTIONS

IMPORTANT:

Do not create a fake application.

Do not create buttons that do nothing.

Do not use mock devices as actual discovered devices.

Do not simulate transfer progress.

Do not replace real file transfer with hardcoded success messages.

Do not use a backend.

Do not generate placeholder implementations for critical networking features.

Implement each feature using real Android APIs.

If a feature is restricted by Android, implement the best supported user-mediated alternative and document the limitation.

Build incrementally in these phases:

Phase 1: Project setup, architecture, theme, navigation.

Phase 2: File manager and file selection.

Phase 3: Local Wi-Fi connection and real file transfer.

Phase 4: QR pairing and secure communication.

Phase 5: Wi-Fi Direct and hotspot support.

Phase 6: Transfer history and persistence.

Phase 7: Group sharing.

Phase 8: Web Share Mode.

Phase 9: Auto reconnect and background reliability.

Phase 10: Testing, optimization, and release.

After every phase:

1. Verify compilation.
2. Resolve errors.
3. Test implemented functionality.
4. Avoid breaking previously completed features.
5. Update documentation.

## 23. FINAL DELIVERABLES

Deliver:

1. Complete Android Studio project.
2. All Kotlin source files.
3. Gradle configuration.
4. AndroidManifest.xml.
5. Compose UI implementation.
6. Database implementation.
7. Networking implementation.
8. Security implementation.
9. QR pairing implementation.
10. Web Share implementation.
11. Unit tests.
12. Integration tests.
13. README.md.
14. Build and installation instructions.
15. Production release configuration.

The final application must compile and run as a real Android application.

Start by creating the complete project foundation and Phase 1.

Do not attempt to generate the entire application as one giant code response. Build and validate each phase before proceeding to the next.

Prioritize functional correctness, Android compatibility, security, maintainability, and excellent user experience over visual complexity.

**PROJECT NAME: ShareDrop**

**TAGLINE: Share Anything. Anywhere. No Internet Required.**
