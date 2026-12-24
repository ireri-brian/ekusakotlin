# EKUSApp

EKUSApp is the student community application for Embu Kimathi University Student Association. The product tagline is **Growing Into Greatness as a Team.**

## Current status

Phase 9 release hardening is underway locally. Phases 1–8 are implemented locally, including authentication, profiles and member search, social feed, announcements, messaging, notifications, administration, and moderation. The app now shows a setup screen instead of crashing when Supabase settings are missing, reports offline state, follows the system dark theme, and blocks cleartext network traffic. Release R8 optimization and external keystore signing are configured. Migration 8 and earlier database changes remain local until applied to Supabase. The notification worker has not been deployed and FCM remains inactive until Firebase is configured. Profile photos, photo/video posts, stories, and message attachments still need secure R2 upload integration.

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

### Android email confirmation links

The app uses `org.ekusa.ekusapp://auth/callback` for Supabase email confirmation. In **Supabase Dashboard → Authentication → URL Configuration**, add this exact URL to **Redirect URLs**. The sign-up request redirects to the app after the confirmation link is verified. Install the rebuilt app on the device before testing; Android opens the app only when the installed app has the matching manifest deep-link filter.

### R2 photo sharing

Photo uploads support JPEG, PNG and WebP up to 4 MiB per image. Profiles, Connect posts, messages, announcements and 24 hour photo statuses use the `media-images` Supabase Edge Function. Images are stored in the configured R2 bucket and loaded through the function using the signed-in user's session.

Link the Supabase CLI to your project, then apply migration 009 and deploy the function:

```powershell
npx supabase db push
npx supabase secrets set --env-file .env.r2
npx supabase functions deploy media-images
```

Create `.env.r2` locally with `R2_ACCOUNT_ID`, `R2_ACCESS_KEY_ID`, `R2_SECRET_ACCESS_KEY` and `R2_BUCKET_NAME`. The file is ignored by Git. Use credentials for the intended bucket. Supabase supplies the function's `SUPABASE_URL`, `SUPABASE_ANON_KEY` and `SUPABASE_SERVICE_ROLE_KEY` at runtime. Rebuild the Android app after deploying. Expired statuses disappear from the app after 24 hours; uploaded objects currently remain in R2 until cleaned up separately.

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

Administration is defined in `supabase/migrations/202612210007_administration.sql`. It adds searchable member operations, Super Administrator role and official-position management, direct permission grants, verified-account controls, temporary suspensions, and audit history. Suspension checks apply in database permissions and write policies; suspended members can sign in to see their status, while social and messaging actions are restricted. After applying the migration in a development project, assign the first Super Administrator through the Supabase SQL editor using that member's profile UUID:

```sql
insert into public.member_roles(member_id, role_id, assigned_by)
select p.id, r.id, p.id
from public.profiles p cross join public.roles r
where p.id = 'replace-with-member-profile-uuid'::uuid and r.code = 'super_admin'
on conflict do nothing;
```

Keep the bootstrap step restricted to the Supabase project owner. The Android interface only exposes member and position administration to authenticated users whose database permissions allow it.

Moderation is defined in `supabase/migrations/202612210008_moderation.sql`. It stores distinct member reports, hides posts at the configured threshold, provides a permission-gated review queue, records moderation events and audit entries, accepts appeals for hidden posts and active suspensions, and lets moderators approve or deny appeals. Members can report posts from the feed, appeal their own hidden or removed posts, appeal an active suspension, and block or unblock members in the directory. Blocking prevents direct conversation creation and message sending between the two accounts. Configure the automatic-hide threshold from 2 to 20 in the Administration screen. The migration has not yet been applied to the configured Supabase project.

Messaging is defined in `supabase/migrations/202612210005_messaging.sql`. It adds direct and group conversations, membership and block checks, message history, read cursors, reactions, and private Realtime presence/typing policies. In Supabase Realtime settings, turn off **Allow public access to channels** and apply the migrations before opening messaging. The configured Supabase project currently responds to API health checks but does not yet expose the `profiles` table from the local migrations, so the new app flows are not live there yet. R2 attachment signing remains unfinished; the FCM worker is prepared but not deployed.

The notification centre is opened from Home. To enable FCM on Android, register `org.ekusa.ekusapp` in Firebase and place its `google-services.json` at `app/google-services.json`; Git ignores this config file. Android requests permission on Android 13 and newer and registers the FID received from Firebase's FCM registration callback after permission is granted.

The VPS worker lives in `backend/notification-worker`. After deploying that directory to `/opt/ekusapp/backend/notification-worker`, install Node.js 22 or later and run `npm install --omit=dev` there. Create `/etc/ekusapp/notifications.env` with `SUPABASE_URL`, `SUPABASE_SERVICE_ROLE_KEY`, and `FCM_SERVICE_ACCOUNT_FILE=/etc/ekusapp/firebase-admin.json`; the worker also accepts optional `NOTIFICATION_POLL_INTERVAL_MS` and `NOTIFICATION_BATCH_SIZE` values. Install the Firebase Admin service-account JSON at the path in `FCM_SERVICE_ACCOUNT_FILE`, then restrict both secret files to the worker account. Copy `ekusapp-notification-worker.service.example` to `/etc/systemd/system/ekusapp-notification-worker.service`, review its `User`, `WorkingDirectory`, and Node.js `ExecStart` path, then run `sudo systemctl daemon-reload` and `sudo systemctl enable --now ekusapp-notification-worker`. Keep the Supabase service-role key and Firebase credentials on the VPS only. The service account must belong to the Firebase project configured for the Android app. The worker has not been installed or started on the VPS. Migrations remain local until they are applied to a Supabase project.

## Build

After Gradle wrapper and Android SDK are installed:

```shell
./gradlew :app:assembleDebug
```

On Windows use `gradlew.bat :app:assembleDebug`. The initial scaffold does not represent production backend or media upload integration as complete.

## GitHub Actions APK build

`.github/workflows/android-build.yml` builds a debug APK on pushes, pull requests, and manual runs. It provisions JDK 17, Gradle 9.3.1, and Android SDK Platform 37 on the GitHub-hosted runner, then uploads the APK as a workflow artifact for 14 days. Add `SUPABASE_URL` and `SUPABASE_ANON_KEY` under the repository's **Settings → Secrets and variables → Actions → Variables** before the first run. These are the public client configuration values that the APK needs; the workflow passes them into Gradle and does not read or upload `.env`. After pushing the repository, open **Actions → Android debug APK → latest run → Artifacts** to download the APK.

## Release build

Release builds enable code and resource optimization. Configure a private upload keystore through environment variables or user-local Gradle properties; release packaging fails when the signing values are missing. The keystore and passwords must stay outside the repository.

Environment variable names:

```text
EKUS_RELEASE_STORE_FILE
EKUS_RELEASE_STORE_PASSWORD
EKUS_RELEASE_KEY_ALIAS
EKUS_RELEASE_KEY_PASSWORD
```

Then build an Android App Bundle with `gradlew.bat :app:bundleRelease`. Before distribution, validate a signed release build on supported Android versions, test TalkBack and large font settings, and confirm Supabase migrations, email setup, Firebase push configuration, and R2 upload services are ready. This workspace currently lacks Gradle wrapper scripts and an Android SDK, so release artifacts have not been built or verified.
