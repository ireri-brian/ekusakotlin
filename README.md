# EKUSApp

EKUSApp is the student community application for Embu Kimathi University Student Association. The product tagline is **Growing Into Greatness as a Team.**

## Current status

Phase 5 is in progress. The app includes email/password authentication, self profile/privacy settings, follow requests, and member search. Connect has a chronological text feed with post creation, likes, comments, bookmarks, repost actions, audience/comment controls, and incremental loading. Home has categorized official announcements, event details, scheduling, permission-gated publishing/pinning, comments, and readership tracking. Messaging now has direct and group text conversations, membership-protected message access, replies, reactions, read cursors, delete-for-everyone, realtime message updates, private-channel typing indicators, and live presence. Profile photos, photo/video posts, stories, and message attachments still need the secure R2 upload service; push delivery remains pending.

See [ARCHITECTURE.md](ARCHITECTURE.md) for the full data model, security design, roadmap, and decisions.

## Requirements

- JDK 17.
- Android Studio and Android SDK Platform 37 plus build tools/platform tools.
- Gradle wrapper (wrapper files need to be generated once Gradle is available).
- Supabase project for Auth, Postgres, and Realtime when backend integration is enabled.
- Cloudflare R2 and Firebase projects for later media and push phases.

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

Announcements are published through permission-checked database functions. Scheduled items are published by a `pg_cron` job; publishing inserts an item in the private announcement push outbox. FCM delivery is not connected yet and will be handled in the notifications phase.

Messaging is defined in `supabase/migrations/202612210005_messaging.sql`. It adds direct and group conversations, membership and block checks, message history, read cursors, reactions, and private Realtime presence/typing policies. In Supabase Realtime settings, turn off **Allow public access to channels** and apply the migrations before opening messaging. The configured Supabase project currently responds to API health checks but does not yet expose the `profiles` table from the local migrations, so the new app flows are not live there yet. R2 attachment signing and FCM delivery remain unfinished.

## Build

After Gradle wrapper and Android SDK are installed:

```shell
./gradlew :app:assembleDebug
```

On Windows use `gradlew.bat :app:assembleDebug`. The initial scaffold does not represent production backend or media upload integration as complete.
