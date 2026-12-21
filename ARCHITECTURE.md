# EKUSApp Architecture and Implementation Plan

**Status:** Implementation reference; Phases 1–8 are implemented locally, Phase 9 hardening is in progress

**Product:** EKUSA student community

**Tagline:** Growing Into Greatness as a Team.

This document records the technical foundation, security model, and phased implementation. Android and backend changes are developed locally and require their migrations to be applied before the corresponding screens can use them against Supabase.

## 1. Workspace and environment inspection

The workspace contains the Android app, Supabase migrations, and a README. The Gradle wrapper and a configured Android SDK are still unavailable in this environment, so an Android build cannot currently be run. The VPS notification worker is prepared but not deployed. Supabase migrations remain local until explicitly applied to a project.

## 2. Recommended architecture

Use a single Android application module initially, divided by feature packages. Keep the option to extract modules if build times or team boundaries justify it. Inside each feature, keep presentation, domain, and data responsibilities distinct:

- **Presentation:** Compose screens/components, navigation entry points, ViewModels, and immutable UI state. ViewModels expose `StateFlow`; Composables render state and send user actions.
- **Domain:** use cases for meaningful workflows, domain models, and repository interfaces. Keep Android and Supabase types out of this layer.
- **Data:** repository implementations, DTOs/mappers, Supabase calls, Room cache/DAO, and DataStore settings. Backend authorization remains authoritative.
- **Core:** design system, navigation shell, shared result/error handling, dispatchers, connectivity state, and dependency injection.

Use Hilt for dependency injection; Kotlin Coroutines and Flow for asynchronous work; Navigation Compose with saveable tab back stacks; Coil for images; Room for explicitly selected offline/cache data; DataStore for local preferences and session-adjacent UI settings; WorkManager for durable uploads/retries. Use Supabase Auth/Postgres/Realtime and a small authenticated HTTPS API for privileged storage and push operations. Avoid a second general-purpose Retrofit backend unless the service contract requires it.

### Proposed project layout

```text
.
├── app/
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/.../ekusapp/
│       │   ├── EkusApplication.kt
│       │   ├── MainActivity.kt
│       │   ├── navigation/                 # app shell, routes, tab state
│       │   ├── core/
│       │   │   ├── design/                 # theme, tokens, shared components
│       │   │   ├── network/                # connectivity, retry policy
│       │   │   ├── database/               # Room database and common converters
│       │   │   ├── data/                   # Supabase client, common DTO/result types
│       │   │   ├── storage/                # authorized upload/download client
│       │   │   └── ui/                     # shared loading/error/empty patterns
│       │   ├── feature/
│       │   │   ├── auth/                   # welcome, sign-in, registration, reset
│       │   │   ├── onboarding/             # verification status and profile setup
│       │   │   ├── home/                   # announcement home
│       │   │   ├── announcements/
│       │   │   ├── connect/                # feed, discovery, stories
│       │   │   ├── posts/
│       │   │   ├── stories/
│       │   │   ├── profile/                # own/other profile, edit, privacy
│       │   │   ├── membership/             # searchable member directory
│       │   │   ├── messaging/              # inbox, conversation, group details
│       │   │   ├── notifications/
│       │   │   ├── administration/
│       │   │   ├── moderation/             # reports and appeals
│       │   │   └── settings/
│       │   └── di/
│       ├── res/
│       └── assets/
├── gradle/libs.versions.toml
├── supabase/
│   ├── config.toml
│   ├── migrations/
│   ├── functions/                          # trusted notification/storage operations
│   └── tests/                              # RLS and workflow tests
├── docs/
│   ├── architecture.md (this proposal)
│   └── operations.md                       # provider setup/runbook, later
├── .env.example
├── .gitignore
├── README.md
├── build.gradle.kts
└── settings.gradle.kts
```

Initial SDK decision: **minSdk 26 (Android 8.0)** to provide broad device coverage while retaining modern platform APIs; the project scaffold uses **compileSdk/targetSdk 37 (Android 17)**, the current stable API at implementation time. The exact Android Gradle Plugin, Kotlin, and library versions are centralized in the version catalog.

## 3. Relational data model

All primary identifiers are UUIDs; timestamps are UTC `timestamptz`; user-authored rows include `created_at`, and mutable rows include `updated_at` where useful. `auth.users` is the identity source. `profiles.id` references it. Do not duplicate credentials or store admission numbers.

```mermaid
erDiagram
  AUTH_USERS ||--|| PROFILES : owns
  PROFILES ||--o{ FOLLOWS : follows
  PROFILES ||--o{ MEMBER_POSITION_ASSIGNMENTS : holds
  OFFICIAL_POSITIONS ||--o{ MEMBER_POSITION_ASSIGNMENTS : assigned
  OFFICIAL_POSITIONS }o--o{ PERMISSIONS : grants
  PROFILES }o--o{ PERMISSIONS : receives
  PROFILES ||--o{ INVITATIONS : creates
  INVITATIONS o|--o{ REFERRALS : attributes
  PROFILES ||--o{ POSTS : authors
  POSTS ||--o{ POST_MEDIA : contains
  POSTS ||--o{ COMMENTS : receives
  PROFILES ||--o{ LIKES : makes
  PROFILES ||--o{ BOOKMARKS : saves
  POSTS ||--o{ REPORTS : reported
  PROFILES ||--o{ STORIES : authors
  STORIES ||--o{ STORY_VIEWS : viewed
  PROFILES ||--o{ CONVERSATION_MEMBERS : joins
  CONVERSATIONS ||--o{ CONVERSATION_MEMBERS : includes
  CONVERSATIONS ||--o{ MESSAGES : contains
  MESSAGES ||--o{ MESSAGE_ATTACHMENTS : includes
  PROFILES ||--o{ ANNOUNCEMENTS : publishes
  ANNOUNCEMENTS ||--o{ ANNOUNCEMENT_VIEWS : viewed
  ANNOUNCEMENTS ||--o{ ANNOUNCEMENT_COMMENTS : receives
  PROFILES ||--o{ NOTIFICATIONS : receives
  PROFILES ||--o{ ADMIN_AUDIT_LOGS : acts
```

Core tables and constraints:

- **Identity/access:** `profiles` (unique normalized username, name, department/course, study year, bio, avatar object key, privacy, verification), `roles`, `permissions`, `role_permissions`, `member_roles`, `official_positions`, `position_permissions`, `member_position_assignments`, `member_permissions`. Only trusted database functions modify role/permission/verification fields.
- **Invites:** `invitations` (creator, token hash, expiry/limits) and `referrals` (new member, invitation, attribution time). Registration remains open without a token.
- **Social:** `follows` unique `(follower_id, followed_id)` and no self-follow; `posts` (author, text, visibility, comment policy, moderation state); `post_media` ordered by position with media metadata/object key; `likes`, `comments`, `bookmarks`, `reposts`; `stories`, `story_views`, `story_reactions`, `story_highlights`, and highlight items. Stories carry `expires_at`; highlight membership preserves selected expired story media according to retention policy.
- **Messaging:** `conversations` (direct/group, creator, title, avatar key), `conversation_members` (role, joined/left, read cursor), `messages` (sender, body/type, reply reference, sent/deleted timestamps), `message_attachments`, `message_reactions`, and short-lived typing/presence state through Realtime presence rather than durable rows. Enforce one canonical direct conversation per unordered member pair, and membership before message access.
- **Announcements:** `announcements` (category, body, scheduled/published timestamps, publisher, pinned state), `announcement_media`, `announcement_views` unique per announcement/member, and `announcement_comments`.
- **Operations/safety:** `notifications`, `notification_preferences`, `content_reports` (unique reporter/post), `moderation_events` (including report IDs that triggered automatic hiding), `moderation_appeals` (post and suspension appeals), `account_suspensions` (start/expiry/reason/issuer), `account_deletion_requests`, `member_blocks`, and append-only `admin_audit_logs`.

Use foreign keys, check constraints, unique constraints, and indexes for feed ordering, username lookup, conversation membership/message time, announcement publication, unread notification lookup, and report status. Keep reposts as relationship rows so original authorship remains clear. Store media references and metadata in Postgres, never binary media.

## 4. Supabase authorization and RLS strategy

Enable RLS on every exposed table. Policies are the final authority; client-side hiding is for user experience only.

- Profiles: authenticated users can read permitted public fields; private profile and content access requires owner, approved visibility relationship, or explicit permitted interaction. Expose a restricted directory projection/RPC for discovery to avoid leaking private fields. Owners update profile fields but never role, verification, or suspension columns.
- Social: authors manage their own posts/stories; reads check profile privacy and content visibility. Likes/comments/follows require an authenticated, unsuspended actor and the relevant visibility/comment rule. Bookmarks are owner-only. Reports are reporter-readable/insert-only; moderation records are admin-only.
- Messaging: select messages only for active conversation members; insert only as self into an active conversation where the sender is a member and not blocked/suspended. Attachments inherit conversation authorization. Membership and group administration changes are checked by trusted functions. The 15-minute delete-for-everyone rule is checked against server time in a database function.
- Announcements: members read published announcements; publisher/scheduler operations require granular permissions evaluated server-side. Members can insert only their own view/comment rows. Readership inspection is permission-gated.
- Administration: role/permission assignment, verification, suspension, content moderation, and audit insertion go through security-definer functions with fixed `search_path`, explicit authorization checks, and narrow inputs. Audit logs deny client update/delete; inserts occur through trusted functions. Service-role credentials are confined to server-side functions and never shipped in Android.
- Suspended members: database functions and mutation policies check active suspension for restricted actions. Define permitted read/access behavior explicitly in policy tests.
- Storage: never rely on bucket names or object keys as authorization. Upload/download authorization is checked server-side and scoped to member and resource. Private media uses short-lived signed access or an authenticated proxy.

Build migration-by-migration, including indexes and policies alongside tables. Add SQL tests for member/admin boundaries, private profiles, cross-member messages, suspended actions, publishing, verification, reports, appeals, and deletion timing. Use a local Supabase development stack where available; never use production credentials in tests.

## 5. Cloudflare R2 design

The Android client authenticates with Supabase and requests an upload authorization from a trusted backend function/service. The service validates the session, permission, declared type/size, target resource, and generated random object key, then returns a short-lived, narrowly scoped presigned upload URL. The client uploads directly to R2 with progress reporting. A completion call validates object metadata and commits the media row. Failed uploads can retry against the same temporary upload intent; expired/unattached objects are cleaned up by a scheduled server job.

Use private buckets and random keys under logical namespaces (`profiles/`, `posts/`, `stories/`, `messages/`, `announcements/`). Keep R2 account credentials and signing keys only in server secrets. Validate actual content type/size, use image transformation/compression on-device where appropriate, and enforce video/file limits server-side. Authorized downloads use short-lived signed URLs; private-message and private-profile media authorization is checked before signing. Save object key, MIME type, byte length, dimensions/duration, checksum, owner, and resource relation in Postgres. Deletion removes/queues object cleanup and database references consistently.

## 6. Navigation and screen map

Unauthenticated flow: **Welcome → Create account / Sign in → Email verification status → Profile setup → App**. Include password reset and recoverable verification/resume states. Do not grant app access that requires a verified email until verification succeeds.

Authenticated app shell, five persistent bottom destinations:

1. **Home:** announcement timeline, category filters, announcement detail/comments, viewer/read state; official compose/schedule/pin actions appear only when authorized.
2. **Connect:** stories row, chronological followed feed, clearly separated discovery suggestions, post detail/comments, member discovery/search, story viewer/replies/reactions.
3. **Create:** post/story choice, text/media editor, caption, audience/comment settings, upload progress and failure recovery.
4. **Messages:** inbox/search, direct or group conversation, conversation details/member management, composer/attachment picker, message actions/reactions/replies.
5. **Profile:** own profile/content tabs, edit profile, privacy/settings; other member profiles expose follow/message/report and profile-appropriate content.

Global destinations: notification centre, member directory, settings/preferences, report/appeal status, and role-restricted administration screens (members, announcements, reports, permissions/positions, audit activity). Keep admin entry points logically separated and permission-gated. Preserve each tab's navigation state when switching tabs; deep links should resolve to the relevant detail screen after authentication.

## 7. Implementation roadmap

1. **Foundation:** wrapper/version catalog, Compose/Hilt setup, theme/tokens, app shell/navigation, environment configuration, Supabase local setup, baseline migrations and README.
2. **Authentication and membership:** Auth flows, verification, profile setup, directory, privacy and profile policies.
3. **Profiles and Connect:** follows, feed pagination, posts/media, interactions, stories/highlights, moderation-aware visibility.
4. **Announcements:** categories, scheduling/publishing, comments, pinning, readership, announcement notification records.
5. **Messaging:** direct/group conversations, realtime lifecycle, attachments, voice notes, reactions, read receipts, push integration.
6. **Notifications:** in-app history/preferences, deduplication, quiet-hour policy, FCM delivery service. Current implementation stores notification history and preferences in Supabase and uses a VPS worker for FCM delivery; Android stores its Firebase configuration locally in the ignored `app/google-services.json` file.
7. **Administration:** permission-gated member operations, verification, temporary suspensions, Super Administrator role and official-position management, and audit log. Implemented locally in migration `202612210007_administration.sql` with an Android admin screen; a project owner must bootstrap the first Super Administrator after applying migrations.
8. **Moderation:** implemented locally in migration `202612210008_moderation.sql`; includes report threshold, hidden-content review, restore/remove, post and suspension appeals, and block enforcement. Apply the migration before using these controls against Supabase.
9. **Release hardening:** underway locally. The app follows system light/dark appearance, syncs system-bar icon contrast, preserves Connect's directory selection across recreation, shows a screen-reader-announced offline state, offers manual retry for data loads, avoids crashing when Supabase build settings are missing, explicitly disables cleartext network traffic, and configures R8 release optimization with signing secrets supplied outside the source tree. Release build, TalkBack/font-scale/device coverage, database RLS review, and offline cache/queued-write validation remain to be completed once the Android toolchain and a migrated development backend are available.

Each phase should finish with a working vertical slice including backend policy and migration, UI states, and relevant automated checks before the next dependent feature. UI-only implementations must remain explicitly marked incomplete.

## 8. Development environment and external configuration

- JDK 17 (available in this workspace), Android Studio with Android SDK/platform tools, emulator or physical test device, and generated Gradle wrapper.
- Kotlin/Compose, Android Gradle Plugin, Hilt, Supabase Kotlin client, Room, DataStore, WorkManager, Coil, and test dependency versions selected as a compatible stable set at project creation and centralized in `gradle/libs.versions.toml`.
- Supabase project/local CLI, PostgreSQL migrations, Auth email/SMTP configuration, Realtime configuration, and backend function secrets.
- Cloudflare R2 bucket and server-side API credentials for signing; credentials stay in backend secret storage.
- Firebase project, Android app registration, FCM configuration, and backend sender credentials for push notifications.
- `.env.example` documents variable names and purpose only. Android receives only public Supabase URL/anon key and Firebase client configuration; no privileged keys. Local secrets are ignored by Git.
- README will document setup, running migrations/functions/tests, configuring providers, and current integration limits. Exact target SDK and dependency versions will be recorded when the foundation is created.

## Decisions to confirm at review

The proposal uses minSdk 26, one app module with feature-oriented packages, and Supabase-backed authorization with a small trusted backend surface for privileged operations. These are the initial defaults for the review. The detailed policies for private-profile follow approval, announcement comment permissions, and retention periods for deleted accounts/media should be settled before their corresponding migrations are implemented.
