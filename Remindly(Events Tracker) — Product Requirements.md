# Remindly(Events Tracker) — Product Requirements Document (PRD)

Version: 1.0  
Platform: Android  
Document Owner: Product Team  
Last Updated: May 2026  

---

# 1. Product Overview

## 1.1 Product Name
Events Tracker

## 1.2 Product Vision
Events Tracker is a modern Android application designed to help users manage and remember important life events such as birthdays, anniversaries, and custom events.

The app automatically imports events from contacts and calendars, allows manual event creation, provides intelligent reminders, and displays upcoming events using a colorful Material Design interface.

The app is designed to work offline-first while offering optional Google account backup and synchronization.

---

# 2. Goals & Objectives

## Primary Goals
- Never let users forget important events
- Provide highly reliable reminders
- Create a visually engaging experience
- Offer effortless importing from contacts and calendar
- Provide customizable reminder schedules
- Enable quick-glance access using widgets

## Secondary Goals
- Reduce manual event management
- Create emotional attachment through personalization
- Build a scalable architecture for future AI features

---

# 3. Target Audience

## Primary Users
- Students
- Professionals
- Families
- Couples
- Elderly users needing reminders

## User Personas

### Persona 1 — Busy Professional
Needs reminders for birthdays and anniversaries due to a busy schedule.

### Persona 2 — Family Organizer
Tracks birthdays, anniversaries, school events, and family functions.

### Persona 3 — Social User
Wants countdowns and visually attractive reminders for favorite events.

---

# 4. Core Features

---

# 4.1 Contacts Integration

## Description
Import birthdays and anniversaries from Android contacts.

## Functional Requirements
- Request READ_CONTACTS permission
- Scan all contacts
- Detect birthdays
- Detect anniversaries
- Auto-create event entries
- Detect duplicate imports
- Allow selective import

## User Flow
1. User grants contacts permission
2. App scans contacts
3. Preview import screen shown
4. User selects contacts
5. Events imported

## Edge Cases
- Missing date formats
- Duplicate names
- Contacts without dates
- Permission denied

---

# 4.2 Calendar Integration

## Description
Import events from device calendar.

## Functional Requirements
- Request calendar permissions
- Read Google Calendar/device calendar events
- Sync recurring events
- Detect all-day events
- Optional calendar selection

## Supported Event Types
- Birthdays
- Anniversaries
- Meetings
- Holidays
- Custom calendar entries

---

# 4.3 Manual Event Creation

## Description
Users can manually create events.

## Required Fields
- Event Name
- Event Date
- Event Category

## Optional Fields
- Notes
- Favorite Toggle
- Reminder Type
- Event Color
- Icon
- Repeat Rule

## Categories
### Default
- Birthday
- Anniversary
- Other

### Custom Categories
User can:
- Create category
- Select icon
- Select color

---

# 4.4 Event Timeline Views

## Timeline Sections
- Today
- Tomorrow
- Next 15 Days
- Next 60 Days

## Sorting Logic
1. Date ascending
2. Favorites priority
3. Birthdays priority

## Event Card Information
- Event title
- Category icon
- Countdown
- Reminder status
- Favorite badge
- Event color

---

# 4.5 Reminder & Notification System

## Reminder Types
### Default Reminder
- 24 hours before event

### Repeating Reminder Options
- Every 2 hours
- Every 3 hours
- Every 6 hours
- Every 12 hours

## Notification Types

### Standard Notification
- Android notification tray

### Heads-up Notification
- Full pop-up notification

### Countdown Notification
For favorite events:
- Real-time countdown
- Remaining hours/minutes

---

# 4.6 Favorite Events

## Features
- Mark/unmark favorite
- Dedicated favorites screen
- Countdown priority
- Widget priority

---

# 4.7 Widgets

## Widget Types

### Small Widget
Shows:
- Next event
- Countdown

### Medium Widget
Shows:
- Multiple upcoming events

### Large Widget
Shows:
- Event list
- Countdowns
- Favorites

## Widget Features
- Resizable
- Refresh automatically
- Click opens app

---

# 4.8 Backup & Restore

## Local Backup
- JSON export
- Manual restore

## Google Backup (Optional)
- Google Drive sync
- Restore after reinstall

---

# 5. User Experience (UX)

---

# 5.1 Design Philosophy

The UI should feel:
- Warm
- Personal
- Colorful
- Minimal
- Fast

---

# 5.2 Design System

## UI Style
Material Design 3

## Primary UI Components
- Cards
- Chips
- FAB
- Bottom Navigation
- Material Dialogs

## Color Coding
| Category | Color |
|---|---|
| Birthday | Orange/Pink |
| Anniversary | Purple |
| Other | Blue/Green |
| Favorite | Gold |

---

# 5.3 Navigation Structure

Bottom Navigation:
- Home
- Favorites
- Calendar
- Settings

---

# 6. Screens & Functional Specifications

---

# 6.1 Splash Screen

## Requirements
- App logo
- Material animation
- Quick loading

---

# 6.2 Onboarding Screen

## Features
- Permission requests
- Import options
- Theme intro

## Permissions
- Contacts
- Calendar
- Notifications

---

# 6.3 Home Screen

## Sections
- Greeting
- Event Tabs
- Upcoming Events
- Favorite Highlights

## FAB
Floating Action Button for adding events.

---

# 6.4 Add/Edit Event Screen

## Features
- Date picker
- Icon picker
- Reminder selector
- Category selector

---

# 6.5 Favorites Screen

## Features
- Favorite event list
- Countdown priority
- Quick actions

---

# 6.6 Calendar Screen

## Features
- Monthly calendar
- Event indicators
- Daily event list

---

# 6.7 Settings Screen

## Settings Options
- Reminder defaults
- Theme
- Backup
- Widget settings
- Permission management

---

# 7. Technical Architecture

---

# 7.1 Recommended Stack

| Component | Technology |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose |
| Architecture | MVVM |
| Database | Room |
| Dependency Injection | Hilt |
| Background Tasks | WorkManager |
| Navigation | Navigation Compose |
| Widgets | Glance/AppWidget |
| Notifications | NotificationCompat |

---

# 7.2 Architecture Pattern

MVVM + Repository Pattern

---

# 7.3 Local Database Schema

## Event Table
| Field | Type |
|---|---|
| id | Long |
| title | String |
| category | String |
| date | Long |
| notes | String |
| favorite | Boolean |
| reminderType | String |
| icon | String |
| color | String |
| source | String |

---

# 7.4 Background Services

## WorkManager Jobs
- Reminder scheduling
- Countdown refresh
- Widget refresh
- Backup sync

---

# 7.5 Notification Engine

## Requirements
- Works under Doze Mode
- Exact alarms support
- Notification channels
- Persistent countdown notifications

---

# 8. Performance Requirements

| Requirement | Target |
|---|---|
| App Launch Time | < 2 seconds |
| Widget Refresh | < 1 second |
| Notification Delay | < 5 seconds |
| Smooth Scrolling | 60 FPS |

---

# 9. Security & Privacy

## Requirements
- All event data stored locally by default
- No third-party analytics initially
- User controls all permissions
- Google sync optional only

---

# 10. Accessibility Requirements

## Features
- Dynamic text sizing
- High contrast support
- Screen reader compatibility
- Touch-friendly UI

---

# 11. Offline Support

## Offline Features
- Event viewing
- Reminder notifications
- Countdown timers
- Widget functionality

Internet required only for:
- Google backup/sync

---

# 12. Error Handling

## Common Errors
- Permission denied
- Calendar unavailable
- Backup failure
- Duplicate imports

## Error UX
- Friendly dialogs
- Retry options
- Fallback behavior

---

# 13. Analytics (Optional Future)

## Possible Metrics
- Reminder engagement
- Favorite events usage
- Widget usage
- Backup usage

---

# 14. Future Roadmap

---

# Version 1.0 (MVP)
- Contacts import
- Calendar import
- Manual events
- Notifications
- Widgets

---

# Version 1.5
- Countdown notifications
- Favorites system
- Backup/restore

---

# Version 2.0
- Cloud sync
- AI greetings
- Smart reminder suggestions
- Event sharing

---

# 15. QA & Testing Requirements

## Testing Types
- Unit testing
- UI testing
- Notification testing
- Widget testing
- Battery optimization testing

## Device Support
- Android 9+
- Tablets
- Foldables

---

# 16. Success Metrics

## KPI Targets
| Metric | Target |
|---|---|
| Reminder Delivery Success | 99% |
| Crash-Free Sessions | 99.5% |
| Widget Engagement | High |
| Daily Active Users | Growing trend |

---

# 17. Risks & Challenges

| Risk | Mitigation |
|---|---|
| Android background restrictions | WorkManager + Exact Alarms |
| Duplicate imports | Deduplication logic |
| Battery optimization issues | User education + whitelist guidance |
| Notification delays | Foreground scheduling strategy |

---

# 18. App Folder Structure

```text
com.eventstracker
│
├── data
├── domain
├── ui
├── widgets
├── notifications
├── contacts
├── calendar
├── backup
├── settings
└── utils








# **Events Tracker — UI/UX Wireframe & Screen Mockups**

### Android App • Material Design 3 • Colorful UI

---

# **1. Design Philosophy**

The app should feel:

* **Warm & Personal** → birthdays/anniversaries are emotional events.
* **Colorful but Clean** → vibrant category colors with uncluttered layouts.
* **Fast & Glanceable** → user should instantly see upcoming events.
* **Modern Android Native** → Material You inspired design.

---

# **2. Navigation Structure**

```text
 ┌─────────────────────┐
 │ Bottom Navigation   │
 ├─────────────────────┤
 │ 🏠 Home             │
 │ ⭐ Favorites        │
 │ 📅 Calendar         │
 │ ⚙ Settings          │
 └─────────────────────┘
```

---

# **3. Home Screen Mockup**

## **Main Layout**

```text
┌────────────────────────────────┐
│ ☀ Good Morning, Ash           │
│ You have 3 upcoming events 🎉 │
├────────────────────────────────┤
│ [ Today ] [ Tomorrow ]         │
│ [ 15 Days ] [ 60 Days ]        │
├────────────────────────────────┤

│ 🎂 Mom Birthday                │
│ Tomorrow • 1 day left          │
│ ████████████████████████       │
│ ❤️ Favorite                    │
│────────────────────────────────│

│ 💍 Rahul & Priya Anniversary   │
│ In 5 days                      │
│ ████████████████████████       │
│ Reminder: Every 6 hours        │
│────────────────────────────────│

│ 🎉 Goa Trip                    │
│ In 12 days                     │
│ ████████████████████████       │

└────────────────────────────────┘

        ⊕ Floating Add Button
```

---

# **4. Event Card Design**

## **Card Structure**

```text
┌────────────────────────────┐
│ 🎂  Mom Birthday           │
│                            │
│ 📅 11 May 2026             │
│ ⏳ 1 day 5h left           │
│                            │
│ 🔔 Reminder: 2h interval   │
│ ⭐ Favorite Event          │
└────────────────────────────┘
```

### **Card Behavior**

* Slight animation on tap.
* Expands to show:

  * Notes
  * Notification settings
  * Edit/Delete actions

---

# **5. Add Event Screen**

```text
┌────────────────────────────┐
│ ← Add New Event            │
├────────────────────────────┤
│ Event Name                 │
│ [_____________________]    │
│                            │
│ Category                   │
│ 🎂 Birthday                │
│ 💍 Anniversary             │
│ 🎉 Custom                  │
│                            │
│ Date                       │
│ [ Select Date ]            │
│                            │
│ Reminder                   │
│ ☑ 24 hours before          │
│ ☑ Every 2 hours            │
│ ☐ Every 6 hours            │
│                            │
│ Favorite Countdown         │
│ ☑ Enable Countdown         │
│                            │
│ [ Save Event ]             │
└────────────────────────────┘
```

---

# **6. Countdown Notification UI**

## **Notification Example**

```text
🎂 Mom Birthday
Starts in 10h 24m

[ Send Wishes ]   [ Snooze ]
```

### Expanded Notification

```text
🎂 Mom Birthday

⏳ Countdown:
10h 24m remaining

🔔 Reminder repeats every 2h

[ Open App ]
[ Snooze ]
[ Dismiss ]
```

---

# **7. Favorites Screen**

Shows pinned/favorite events with large countdowns.

```text
┌────────────────────────────┐
│ ⭐ Favorite Events         │
├────────────────────────────┤

│ 🎂 Mom Birthday            │
│ 10h 24m remaining          │
│ ████████████████           │

│ 💍 Anniversary             │
│ 4 days left                │
│ ████████████████           │

└────────────────────────────┘
```

---

# **8. Calendar Screen**

## Monthly View

```text
 May 2026

 Mo Tu We Th Fr Sa Su

 1  2  3  4  5
 6  7  8  9 10
11🎂 12 13💍 14
```

### Clicking a date shows:

* All events
* Countdown
* Reminder status

---

# **9. Widget Designs**

---

## **Small Widget (2x2)**

```text
🎂 Mom Birthday
Tomorrow
⏳ 1 day left
```

---

## **Medium Widget (4x2)**

```text
Upcoming Events

🎂 Mom Birthday — Tomorrow
💍 Anniversary — 5 days
🎉 Trip — 12 days
```

---

## **Large Widget (4x4)**

```text
EVENTS TRACKER

🎂 Mom Birthday
⏳ 10h left

💍 Anniversary
⏳ 5 days left

🎉 Goa Trip
⏳ 12 days left
```

---

# **10. Settings Screen**

```text
┌────────────────────────────┐
│ ⚙ Settings                 │
├────────────────────────────┤

│ 🔔 Default Reminder        │
│ 24 hours before            │

│ ☁ Backup & Restore         │
│ Google Account Sync        │

│ 🎨 Theme                   │
│ Colorful Material UI       │

│ 🧩 Widgets                 │
│ Configure Widgets          │

│ 🔒 Permissions             │
│ Contacts / Calendar        │

└────────────────────────────┘
```

---

# **11. Suggested Color System**

| Category      | Color         |
| ------------- | ------------- |
| Birthday      | Orange / Pink |
| Anniversary   | Purple        |
| Custom Events | Blue / Green  |
| Favorites     | Gold Accent   |

Material You dynamic theming can adapt colors automatically.

---

# **12. Recommended Android Architecture**

## Architecture

```text
MVVM + Repository Pattern
```

## Recommended Libraries

| Purpose              | Library            |
| -------------------- | ------------------ |
| UI                   | Jetpack Compose    |
| Local DB             | Room               |
| Background Tasks     | WorkManager        |
| Notifications        | NotificationCompat |
| Widgets              | Glance/AppWidget   |
| Dependency Injection | Hilt               |
| Navigation           | Navigation Compose |

---

# **13. Suggested Folder Structure**

```text
com.eventstracker
│
├── data
├── ui
├── widgets
├── notifications
├── calendar
├── contacts
├── settings
├── backup
└── utils
```

---

# **14. Advanced Features (Optional v2)**

### Smart Suggestions

* “You forgot to wish Rahul last year.”

### Quick Actions

* Call/message directly from event card.

### AI Greeting Generator

* Generate birthday wishes automatically.

### Smart Auto-detection

* Detect anniversaries from contact labels.

---

# **15. Recommended App Name Variations**

If “Events Tracker” is unavailable:

* EventAura
* LifeDates
* DayPulse
* CelebrateX
* EventNest
* Remindly
* EverDates
* MemoDays

---

# **16. Development Priority Roadmap**

## MVP (Version 1)

✅ Contacts import
✅ Calendar sync
✅ Manual events
✅ Notifications
✅ Widgets

## Version 1.5

✅ Google backup
✅ Countdown notifications
✅ Favorites

## Version 2

✅ Cloud sync
✅ AI greeting suggestions
✅ Smart reminders
