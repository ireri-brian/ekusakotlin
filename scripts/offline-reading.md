# Offline reading

The Android app stores encrypted, account-scoped snapshots using an Android Keystore AES-GCM key. Snapshots expire after one hour. The cache is capped at 64 MiB and is cleared on sign-out or account change.

Recent chat history is loaded when opened. The inbox also preloads up to ten recent conversations without marking them read. Each snapshot contains up to 80 ordinary messages. View-once and expiring messages are excluded, and their photos are never prefetched. Ordinary photos are prefetched in bounded batches and cached after viewing.

The app also saves the recent feed, published announcements, unexpired story metadata, notifications, the signed-in member's profile, and repeated directory searches. Feed pagination can retain up to 100 posts. Availability depends on a successful earlier online sync and cache space.

Offline mode is read-only. Sending messages, publishing, changing settings and other server actions require a connection. Visible screens refresh when connectivity returns. Cached content may be out of date until then.

## Manual test

1. Sign in online and open a conversation, the feed, stories and announcements. Allow background preloading to finish.
2. Enable airplane mode and reopen the app. Check saved content and ordinary photos.
3. Confirm view-once and expiring messages are absent from saved chat history.
4. Reconnect and check that the visible screen refreshes. Sign out and confirm the next account cannot read the previous account's cache.


