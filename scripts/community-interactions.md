# Community interactions rollout

The Android changes require migrations 016 and 017 and the media-voice Edge Function. Apply them to a development project first.

## Deploy

From the repository root, use the linked Supabase project and the CLI home you used when signing in.

```powershell
$env:SUPABASE_HOME = (Join-Path (Get-Location) ".supabase-cli-home")
npx supabase db push --remote --dry-run
npx supabase db push --remote
npx supabase secrets set --env-file .env.r2
npx supabase functions deploy media-voice --use-api
```

The voice function uses the same R2 bucket and secrets as media-images. Keep .env.r2 outside Git. Both functions validate the bearer token with Supabase Auth. Build and install a new APK using the GitHub Actions workflow after the migrations and function deployment.

## Device checks

- Create a post with several photos, swipe through them, and check the cover and visibility from a second account.
- Reply to a comment, like it, and confirm the thread after reopening the sheet.
- Search from the Home menu for a member, post, event and announcement. Check private posts using an account without access.
- Save a post to a named collection, open Saved collections from Home, remove a post and delete a collection.
- Record, preview and send a voice message. Test microphone denial, cancellation, playback and access from a non-member account.
- Long press a chat message to choose a reaction. Check the count from the other participant.
- Open a story as another member, then inspect Viewers from its owner account.
- RSVP to an event and open the calendar editor. Check the countdown as time passes.
- Expand a group in Notifications and mark it read.
- In Profile settings, try Reduce motion, High contrast and Text size. Restart the app to confirm the settings persist.

Voice recordings are limited to 60 seconds in the app and 2 MiB at the upload endpoint. Uploaded voice files are private and downloaded on demand. Unused uploads can remain in R2 if a message or post fails to publish; schedule cleanup before production use.
