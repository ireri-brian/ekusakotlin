-- Optional development data. Run with psql and -v author_id=YOUR_EXISTING_PROFILE_UUID.
-- These are real public posts. Use a test account/project.
\set ON_ERROR_STOP on
\if :{?author_id}
begin;
insert into public.posts (id, author_id, body, visibility, comment_policy)
select seed.id, p.id, seed.body, 'public', 'everyone'
from public.profiles p
cross join (values
  ('e7a5e001-0000-4000-8000-000000000001'::uuid, 'Campus study meetup: anyone interested in a group revision session this week? Share your preferred time in the comments.'),
  ('e7a5e001-0000-4000-8000-000000000002'::uuid, 'What is one tip you would give a first-year student at Embu? Let us build a helpful list together.'),
  ('e7a5e001-0000-4000-8000-000000000003'::uuid, 'Community photo challenge: share a favorite spot on campus and tell us what makes it special.')
) as seed(id, body)
where p.id = :'author_id'::uuid
on conflict (id) do nothing;
commit;
\else
\echo 'Provide -v author_id=EXISTING_PROFILE_UUID'
\endif

