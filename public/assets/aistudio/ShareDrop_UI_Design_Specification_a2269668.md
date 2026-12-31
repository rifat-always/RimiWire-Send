# ShareDrop — UI & Visual Design Specification

> **Purpose:** A fixed visual and screen specification for the existing ShareDrop Android app. Use this document as the single source of truth so the design does not keep changing between screens or development sessions.

## 1. Product feel

ShareDrop should feel like a polished, dependable Android utility made by a thoughtful product team — not a generic AI-generated app template.

**Personality:** calm, confident, modern, practical, friendly but not childish. The app should be minimal without feeling empty. Users should understand the main actions within seconds.

**Avoid:** generic AI dashboards, excessive gradients, glowing borders, glassmorphism, floating blobs, nested cards, random decorative icons, oversized headings, inconsistent buttons, fake statistics, fake device lists, fake transfer progress and decorative animations.

The app must look like one coherent product. Do not invent a different visual style for each screen.

## 2. Visual direction

Use a quiet, premium utility-app aesthetic inspired by well-designed Android system apps.

- Main surfaces: deep charcoal in dark mode; warm off-white in light mode.
- Main accent: fresh teal-green, used sparingly for important actions and selected states.
- Secondary accent: muted blue for supporting information.
- Shapes: moderately rounded and consistent.
- Layout: clear hierarchy, clean alignment, efficient spacing.
- Icons: one consistent outlined Material icon family.
- Motion: short and purposeful, never decorative.

## 3. Color system

Define these as shared theme tokens. Do not hardcode colors separately on each screen.

### Dark theme

| Token | Color | Usage |
|---|---|---|
| `background` | `#101416` | Main app background |
| `surface` | `#171E20` | Cards and sheets |
| `surfaceElevated` | `#20292B` | Dialogs and menus |
| `surfaceVariant` | `#263235` | Secondary containers |
| `primary` | `#55D6BE` | Main CTA and selected states |
| `onPrimary` | `#08211D` | Text/icons on primary |
| `secondary` | `#91B8D1` | Supporting information |
| `textPrimary` | `#F2F6F5` | Main text |
| `textSecondary` | `#AAB8B6` | Supporting text |
| `outline` | `#3A4849` | Borders and dividers |
| `success` | `#65C99A` | Completed / connected |
| `warning` | `#E7B96B` | Waiting / caution |
| `error` | `#F08B86` | Failed / error |

### Light theme

| Token | Color | Usage |
|---|---|---|
| `background` | `#F5F7F6` | Main app background |
| `surface` | `#FFFFFF` | Cards and sheets |
| `surfaceElevated` | `#FFFFFF` | Dialogs and menus |
| `surfaceVariant` | `#EAF0EE` | Secondary containers |
| `primary` | `#087F70` | Main CTA and selected states |
| `onPrimary` | `#FFFFFF` | Text/icons on primary |
| `secondary` | `#426D86` | Supporting information |
| `textPrimary` | `#172321` | Main text |
| `textSecondary` | `#62716E` | Supporting text |
| `outline` | `#D5DEDB` | Borders and dividers |
| `success` | `#21845B` | Completed / connected |
| `warning` | `#986313` | Waiting / caution |
| `error` | `#B8423D` | Failed / error |

**Color rules**
1. Teal is the brand accent; do not paint every icon and surface teal.
2. Primary buttons use the primary color. Secondary actions use neutral surfaces or outlines.
3. Status colors communicate real states only.
4. Never communicate status by color alone; include a label or icon.
5. Maintain readable contrast in both themes.
6. Theme switching must update screens, dialogs, bottom sheets, navigation and status components.

## 4. Typography

Use Roboto or the platform's default Android sans-serif.

| Style | Size | Weight | Use |
|---|---:|---|---|
| Display | 30sp | Bold | Rare screen headline |
| Headline | 24sp | SemiBold | Main screen title |
| Title | 18sp | SemiBold | Section/card title |
| Body | 15–16sp | Normal | Main content |
| Body small | 13–14sp | Normal | Supporting text |
| Label | 12sp | Medium | Captions and metadata |
| Button | 14–15sp | SemiBold | Button labels |

Use sentence case, not ALL CAPS. Avoid oversized headings on utility screens. Use tabular numerals for file sizes, speeds, percentages and time. Do not make supporting text extremely faint.

## 5. Layout, spacing and shapes

Use an 8dp spacing rhythm.

- 4dp: icon-to-label spacing.
- 8dp: compact internal spacing.
- 12dp: related elements.
- 16dp: standard screen padding.
- 20dp: section spacing.
- 24dp: major section separation.
- 32dp: large separation.

**Corner radius**
- Chips and small controls: 10dp.
- Buttons and input fields: 14dp.
- Cards and bottom sheets: 18dp.
- Large feature panels: 22dp.
- Icon buttons: circular.

Standard horizontal screen padding: 20dp. Keep content aligned to a consistent edge. Use dividers for dense lists rather than turning every row into a card. Constrain content width on tablets; do not stretch phone layouts. Respect system bars, cutouts, keyboard insets and gesture navigation.

## 6. Navigation

Use three bottom navigation destinations:

1. **Home** — send, receive and connection options.
2. **Files** — browse device files.
3. **History** — previous and current transfers.

Place Settings in the top app bar as an icon action. Do not add a separate bottom navigation destination just for Settings.

Clearly indicate the selected destination. Preserve screen state when switching tabs where practical. Use standard Android back behavior. Hide bottom navigation during focused full-screen flows such as QR scanning or active transfer when it reduces usable space. Main navigation must have both icons and labels.

## 7. Home screen

The home screen is the most important screen. It should be immediately understandable and action-focused.

**Header**
- Small ShareDrop brand mark and app name.
- Short line: **“Share files, your way.”**
- Settings icon on the right.
- No oversized hero illustration.

**Main actions**

Show two prominent action panels side by side when width allows; stack them on compact screens.

**Send**
- Icon: send/upload.
- Title: “Send files”.
- Description: “Choose files and share with nearby devices.”
- Primary visual emphasis.

**Receive**
- Icon: download/inbox.
- Title: “Receive files”.
- Description: “Make this device ready to receive.”

Both panels must have comfortable touch targets and use the same component style.

**Connection options**

Below the main actions, show a section titled **“Connection options”** with compact rows:
- Nearby devices
- Scan QR code
- Web Share

Each row has one icon, a concise title, one-line description and trailing arrow/status. Only show methods supported by the device. Explain required permissions/setup when the user selects an option rather than filling the home screen with warnings.

**Recent activity**

Show the latest two or three real transfers, if available: file name, Sent/Received, date/time and status. If there is no history, show: **“Your recent transfers will appear here.”**

Never show invented device counts, transfer speeds or usage statistics.

## 8. Send flow

Keep the send flow linear and predictable.

### Step 1 — Choose files
- Title: **“Choose files”**.
- Prefer Android's Storage Access Framework/system picker where appropriate.
- If an in-app browser exists, provide categories: Recent, Images, Videos, Audio, Documents and Other.
- Show file name, type, size and selection state.
- Sticky bottom action area shows selected file count and total size.
- Main CTA: **“Continue”**.
- Allow removing selected files before continuing.

### Step 2 — Choose a connection
Show Nearby devices, QR code and Web Share as clear options, with a short plain-language explanation for each. Avoid networking jargon.

### Step 3 — Find a device
- Title: **“Looking for devices”**.
- Subtle scanning indicator and clear status.
- Device rows show device name, device type if known and connection status.
- Visible Refresh action.
- “Having trouble?” help link with practical troubleshooting.
- Empty state: **“No devices found yet”**, followed by simple checks.

Never display fake nearby devices.

### Step 4 — Confirm sharing
Show recipient device name, file count and total size. Provide a clear **“Send files”** confirmation button and a cancel/back option. Do not start transferring unexpectedly as soon as a device is selected.

## 9. Receive flow

- Title: **“Ready to receive”**.
- Use a simple receiver icon or small illustration, not a large decorative graphic.
- Show this device's name.
- Explain that the device is discoverable only while receiving is active.
- Main CTA: **“Start receiving”**.
- Active state: **“Waiting for sender…”**.
- Provide a clear Stop receiving action.
- For an incoming request, show sender name, file count and total size.
- Require approval or decline. Never automatically accept unknown incoming files.

## 10. QR pairing

**Show my QR**
- Title: **“Connect with QR code”**.
- Place the QR code in a clean, high-contrast panel.
- Instruction: **“Scan this code from the other device.”**
- Show session expiry clearly.
- Provide refresh when the session expires.
- Never expose permanent secrets or long technical tokens.

**Scan QR**
- Full-screen camera preview with a clear scanning frame.
- Instruction: **“Place the QR code inside the frame.”**
- Torch control if supported.
- Manual fallback if camera access is unavailable.
- After scanning, show a pairing confirmation before connecting.

## 11. Transfer progress

This screen should be highly readable and reassuring.

- Top label: “Sending files” or “Receiving files”.
- Show the file name or batch name.
- One prominent progress indicator.
- Show percentage and transferred size, e.g. `42%` and `420 MB of 1 GB`.
- Show current speed and estimated time only when reliable data exists.
- For multiple files, show completed file count.
- Provide a clear Cancel transfer action.

Progress must reflect actual bytes transferred. Do not use fake animation or jump values. During a temporary pause, show “Reconnecting…” or “Waiting for connection…” instead of freezing silently. Confirm before cancelling a transfer already underway.

**Completion**
- Small success icon.
- Title: **“Transfer complete”**.
- Show total files and size.
- Main action: **“Open files”**.
- Secondary action: **“Done”**.
- At most one restrained success animation.

**Failure**
- Explain the problem in plain language.
- Provide an actionable recovery option such as “Try again”.
- Preserve enough context to explain what failed.
- Never show raw stack traces or exception messages.

## 12. Group sharing

- Title: **“Share with a group”**.
- Show recipients as compact device rows/chips.
- Show one overall summary plus individual device status.
- A failure on one device must not make successful transfers appear failed.
- Allow retrying only failed recipients where supported.
- Avoid a dashboard full of tiny progress circles.

## 13. Web Share

Web Share should look like a focused sharing session, not a web hosting control panel.

- Title: **“Web Share”**.
- Explain that both devices need to be on the same reachable local network.
- Show the temporary local address in a selectable/copyable field.
- Show a QR code for opening the page on another device.
- Show session status and remaining time.
- Main action: **“Start Web Share”** / **“Stop Web Share”**.
- Show active uploads/downloads as simple file rows.
- Explain when the session ends.
- Never present a permanent public URL; the address is temporary and local to the session.

## 14. Files screen

Make this a lightweight file browser.

**Header:** “Files”, search, sort and filter controls.

**Categories:** Recent, Images, Videos, Audio, Documents, Other. Use a horizontal category selector.

**File rows**
- Appropriate file-type icon or thumbnail.
- File name.
- File size and modified date.
- Selection state when multi-select is active.

**Interactions**
- Tap to preview/open when supported.
- Long press to enter selection mode.
- Support multi-select.
- Share, rename, delete and details where permitted.
- Confirm destructive actions.
- Respect Android storage permissions and SAF access. Never imply access to files the app has not been granted.

Empty state: **“No files in this category.”**

## 15. History screen

History is a chronological list, not an analytics dashboard.

Each item shows file name (or “3 files”), Sent/Received, date/time, status and total size.

Filters: All, Sent, Received, Failed.

Transfer details may show files, source/destination device, date, duration if available and final status. Provide a clear clear-history action with confirmation. Clearing history must not delete actual files from device storage.

## 16. Settings screen

Group settings into clear sections.

**Appearance**
- Theme: System / Light / Dark.
- Dynamic color only if it is implemented consistently.

**Sharing**
- Device name.
- Default download location.
- Auto reconnect.
- Group concurrency only if it is a real supported setting.

**Web Share**
- Default session duration.
- Automatic session stop behavior.

**Notifications**
- Transfer notifications.
- Completion notifications.

**Privacy & storage**
- Clear transfer history.
- Explain local-only operation.
- Explain what information is stored on the device.

**About**
- App version.
- Open-source licences, if applicable.
- Privacy policy, if applicable.
- Contact/feedback, if implemented.

Do not add settings that do not actually change app behavior.

## 17. Reusable components

Build a small component library and reuse it consistently:

- `AppTopBar`
- `BottomNavigationBar`
- `PrimaryButton`
- `SecondaryButton`
- `IconActionButton`
- `SectionHeader`
- `ActionCard`
- `ConnectionOptionRow`
- `DeviceListItem`
- `FileListItem`
- `TransferListItem`
- `StatusBadge`
- `EmptyState`
- `LoadingState`
- `ErrorState`
- `ConfirmDialog`
- `PermissionExplanationSheet`
- `TransferProgressPanel`

Every component must support both themes and use consistent padding, typography, shape and interaction feedback.

## 18. Interaction and motion

Use motion only to communicate state changes.

- Screen transitions: subtle, standard Android transitions.
- Button press: restrained ripple/tonal feedback.
- File selection: immediate visual feedback.
- Device discovery: add rows smoothly without shifting the whole layout unnecessarily.
- Transfer progress: update from real transfer values.
- Success: one brief confirmation animation.
- Dialogs and bottom sheets: standard Android motion.

Respect system animation settings. Avoid long or distracting animations.

## 19. Accessibility

- Minimum touch target: 48dp.
- Support Android font scaling.
- Maintain readable contrast.
- Add content descriptions to meaningful icons.
- Never rely on color alone for transfer status.
- Keep important actions reachable on common phone sizes.
- Support keyboard and screen-reader navigation.
- Avoid tiny close buttons and tightly packed controls.
- Make error messages actionable and understandable.

## 20. Responsive behavior

The app is phone-first.

- Compact phones: stack Send and Receive panels vertically.
- Wider phones: use a balanced two-column layout for those actions.
- Tablets/landscape: constrain content width; use wider list/detail layouts only when helpful.
- Do not stretch every card across the whole screen.
- Keep QR, camera, file selection and transfer screens usable in landscape where supported.

## 21. Instructions for updating the existing project

This is a UI refinement task for an app that already exists.

**Do not rebuild the app from scratch. Do not replace working features with mock screens.**

Before editing:
1. Inspect the existing project structure and navigation.
2. Identify current screens, components, theme files and state sources.
3. Preserve working networking, file access, transfer, database and permission logic.
4. Map current screens to this specification.
5. Make changes in small, verifiable steps.

During implementation:
- Centralize colors, typography, shapes and spacing in a shared design system.
- Reuse components rather than duplicating styles.
- Keep UI state connected to real app state.
- Do not hardcode fake devices, file lists, speeds, progress or history.
- Do not remove existing features just because they are not described here.
- Do not add dependencies without a real need.
- Complete both dark and light themes.
- Keep compatibility with the project's existing Android versions.

If a described feature does not exist in the current project, do not pretend it works. Keep its entry point only if it is already part of the product plan, and show an honest unavailable/setup state.

## 22. Final quality checklist

- [ ] Send and Receive are immediately obvious on Home.
- [ ] Every screen follows the same design system.
- [ ] Dark theme is carefully designed, not merely inverted.
- [ ] Light theme has equally good contrast and hierarchy.
- [ ] Navigation is consistent and predictable.
- [ ] Buttons, rows, cards and dialogs have consistent shapes.
- [ ] Empty, loading, error, permission and success states exist.
- [ ] Long file names and device names do not break layouts.
- [ ] Transfer progress reflects real transfer state.
- [ ] No fake statistics or fake device discovery.
- [ ] No screen is overloaded with cards or decoration.
- [ ] Touch targets and text work on smaller phones.
- [ ] System bars, keyboard and gesture navigation are handled.
- [ ] Existing functionality still works after UI changes.

## 23. Instruction to the coding AI

Treat this document as the fixed UI/UX specification for ShareDrop. Do not ask the user to choose the theme, palette, layout style or screen structure again. Use the decisions above.

First inspect the existing codebase. Then implement the shared design system and update the existing screens to match it. Preserve the current architecture and all working functionality. Do not generate a new project or replace real functionality with placeholders.

The final app should feel like a carefully designed, production-ready Android utility: clean, consistent, calm, fast and genuinely pleasant to use.
