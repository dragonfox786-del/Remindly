# Remindly - Events Tracker

A modern Android application for managing and remembering important life events like birthdays, anniversaries, and custom events.

## Features

- **Event Management**: Create, edit, and delete events
- **Categories**: Birthday, Anniversary, and custom events
- **Timeline Views**: Today, Tomorrow, 15 Days, 60 Days
- **Favorites**: Mark important events for priority tracking
- **Calendar View**: Monthly calendar with event indicators
- **Reminders**: Configurable notifications (24h, 6h, 3h, 2h intervals)
- **Widgets**: Home screen widget support
- **Offline First**: Works without internet connection

## Tech Stack

- **Language**: Kotlin
- **UI**: Jetpack Compose
- **Architecture**: MVVM + Repository Pattern
- **Database**: Room
- **DI**: Hilt
- **Navigation**: Navigation Compose
- **Background**: WorkManager
- **Widgets**: Glance

## Getting Started

1. Clone the repository
2. Open in Android Studio
3. Sync Gradle
4. Run on device/emulator

## Building

Debug APK builds automatically via GitHub Actions on push to main branch.

- Debug APKs use the repository's fixed test key for repeatable private device installs.
- Release APKs produced by CI are unsigned. Sign a production release with a private key kept outside this repository.
- The fixed debug key is only for repeatable private device installs; never use it for a public production release.

## Local-first backup policy

Android system cloud backup and device-transfer backup are disabled. The daily automatic backup
is a single atomic JSON file in app-private internal storage and is intended for same-device recovery.
Use Settings → Backup & Data → Export Backup to create a portable JSON copy in Downloads before
migrating, reinstalling, or moving to another phone.

Or build locally:
```bash
./gradlew assembleDebug
```

## Permissions

- READ_CONTACTS - Import birthdays from contacts
- READ_CALENDAR - Sync calendar events
- POST_NOTIFICATIONS - Event reminders
- SCHEDULE_EXACT_ALARM - Precise reminders