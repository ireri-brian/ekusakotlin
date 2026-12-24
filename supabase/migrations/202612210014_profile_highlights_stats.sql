create table public.profile_highlights (
    member_id uuid not null references public.profiles(id) on delete cascade,
    post_id uuid not null references public.posts(id) on delete cascade,
    created_at timestamptz not null default now(),
    primary key (member_id, post_id)
);
alter table public.profile_highlights enable row level security;
create policy read_highlights on public.profile_highlights for select to authenticated
    using (public.can_view_post(post_id));
create policy own_highlights on public.profile_highlights for all to authenticated
    using (member_id = auth.uid())
    with check (member_id = auth.uid() and public.current_member_is_active()
      and exists (select 1 from public.posts p where p.id = post_id and p.author_id = auth.uid()));
grant select, insert, delete on public.profile_highlights to authenticated;

create or replace function public.my_profile_stats()
returns table(followers bigint, "following" bigint, posts bigint)
language sql stable security definer set search_path = '' as $$
    select (select count(*) from public.follows where followed_id = auth.uid() and state = 'accepted'),
           (select count(*) from public.follows where follower_id = auth.uid() and state = 'accepted'),
           (select count(*) from public.posts where author_id = auth.uid())
    where auth.uid() is not null and public.current_member_is_active()
$$;
revoke all on function public.my_profile_stats() from public;
grant execute on function public.my_profile_stats() to authenticated;
