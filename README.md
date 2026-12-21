# EKUSApp

EKUSApp is the student community application for Embu Kimathi University Student Association. The product tagline is **Growing Into Greatness as a Team.**

## Current status

Phase 6 is in progress. The app includes email/password authentication, self profile/privacy settings, follow requests, and member search. Connect has a chronological text feed with post creation, likes, comments, bookmarks, repost actions, audience/comment controls, and incremental loading. Home has categorized official announcements, event details, scheduling, permission-gated publishing/pinning, comments, and readership tracking. Messaging has direct and group text conversations, membership-protected access, replies, reactions, read cursors, delete-for-everyone, realtime updates, typing indicators, and live presence. Notifications now have an in-app history, read state, push preferences, quiet-hour scheduling, FID registration, and an FCM worker prepared for the VPS. The worker has not been deployed and FCM remains inactive until Firebase is configured. Profile photos, photo/video posts, stories, and message attachments still need secure R2 upload integration.

See [ARCHITECTURE.md](ARCHITECTURE.md) for the full data model, security design, roadmap, and decisions.

## Requirements

- JDK 17.
- Android Studio and Android SDK Platform 37 plus build tools/platform tools.
- Gradle wrapper (wrapper files need to be generated once Gradle is available).
- Supabase project for Auth, Postgres, and Realtime when backend integration is enabled.
- Cloudflare R2 for media uploads.
- Firebase project and Android app registration to enable push delivery.

## Configure

Put the public Supabase URL and anon key into user-local Gradle properties (for example `~/.gradle/gradle.properties`):

```properties
supabaseUrl=https://your-project.supabase.co
supabaseAnonKey=your-public-anon-key
```

These are public client values. Never put a service-role key, R2 secret, or FCM service credential in Android or Gradle properties consumed by the app. `.env.example` documents backend-only variable names without real values.

## Database

Install the Supabase CLI, link a development project or start the local stack, then apply migrations:

```shell
supabase start
supabase db reset
```

Review migrations before applying them to a shared environment. New product tables and policies must be added through migrations.

The member directory uses an authenticated RPC that returns only basic directory fields and follow state. This lets members discover private accounts and request access without exposing private profile content or posts.

The social feed uses RLS-protected `posts`, `post_likes`, `post_comments`, `post_bookmarks`, and `post_reposts` tables. Its feed and comment RPCs use invoker rights. Apply migrations before using the social screens; the configured Supabase project currently responds to API health checks but does not yet expose the `profiles` table from the local migrations.

Announcements are published through permission-checked database functions. Scheduled items are published by a `pg_cron` job. Migration `202612210006_notifications.sql` creates deduplicated in-app notifications for announcements, announcement comments, follow activity, and messages. It also queues per-device FCM delivery, retries failures, and postpones pushes during a member's configured quiet hours.

Messaging is defined in `supabase/migrations/202612210005_messaging.sql`. It adds direct and group conversations, membership and block checks, message history, read cursors, reactions, and private Realtime presence/typing policies. In Supabase Realtime settings, turn off **Allow public access to channels** and apply the migrations before opening messaging. The configured Supabase project currently responds to API health checks but does not yet expose the `profiles` table from the local migrations, so the new app flows are not live there yet. R2 attachment signing remains unfinished; the FCM worker is prepared but not deployed.

The notification centre is opened from Home. To enable FCM on Android, register `org.ekusa.ekusapp` in Firebase and place its `google-services.json` at `app/google-services.json`; Git ignores this config file. Android requests permission on Android 13 and newer and registers the FID received from Firebase's FCM registration callback after permission is granted.

The VPS worker lives in `backend/notification-worker`. After deploying that directory to `/opt/ekusapp/backend/notification-worker`, install Node.js 22 or later and run `npm install --omit=dev` there. Create `/etc/ekusapp/notifications.env` with `SUPABASE_URL`, `SUPABASE_SERVICE_ROLE_KEY`, and `FCM_SERVICE_ACCOUNT_FILE=/etc/ekusapp/firebase-admin.json`; the worker also accepts optional `NOTIFICATION_POLL_INTERVAL_MS` and `NOTIFICATION_BATCH_SIZE` values. Install the Firebase Admin service-account JSON at the path in `FCM_SERVICE_ACCOUNT_FILE`, then restrict both secret files to the worker account. Copy `ekusapp-notification-worker.service.example` to `/etc/systemd/system/ekusapp-notification-worker.service`, review its `User`, `WorkingDirectory`, and Node.js `ExecStart` path, then run `sudo systemctl daemon-reload` and `sudo systemctl enable --now ekusapp-notification-worker`. Keep the Supabase service-role key and Firebase credentials on the VPS only. The service account must belong to the Firebase project configured for the Android app. The worker has not been installed or started on the VPS. Migrations remain local until they are applied to a Supabase project.

## Build

After Gradle wrapper and Android SDK are installed:

```shell
./gradlew :app:assembleDebug
```

On Windows use `gradlew.bat :app:assembleDebug`. The initial scaffold does not represent production backend or media upload integration as complete.
