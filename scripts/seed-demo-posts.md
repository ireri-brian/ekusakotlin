# Optional sample posts

The seed script creates three real public text posts under an existing profile. Use a development Supabase project and a test account. It is never run by migrations.

With PostgreSQL's `psql` installed and `DATABASE_URL` set to the development database connection string, run in PowerShell

```powershell
psql "$env:DATABASE_URL" -v author_id=YOUR_TEST_PROFILE_UUID -f scripts/seed-demo-posts.sql
```

Replace `YOUR_TEST_PROFILE_UUID` with the test profile's UUID. The script uses fixed post IDs, so rerunning it does not duplicate posts. It inserts nothing if the profile does not exist.

To remove the sample posts, run this SQL in the same development project's SQL editor, replacing the UUID with the same test profile ID

```sql
delete from public.posts
where author_id = 'YOUR_TEST_PROFILE_UUID'::uuid
  and id in (
    'e7a5e001-0000-4000-8000-000000000001'::uuid,
    'e7a5e001-0000-4000-8000-000000000002'::uuid,
    'e7a5e001-0000-4000-8000-000000000003'::uuid
  );
```

