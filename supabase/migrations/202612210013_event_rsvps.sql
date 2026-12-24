create table public.event_rsvps (
    announcement_id uuid not null references public.announcements(id) on delete cascade,
    member_id uuid not null references public.profiles(id) on delete cascade,
    created_at timestamptz not null default now(),
    primary key (announcement_id, member_id)
);
alter table public.event_rsvps enable row level security;
create policy own_event_rsvps on public.event_rsvps for all to authenticated
    using (member_id = auth.uid() and public.current_member_is_active())
    with check (member_id = auth.uid() and public.current_member_is_active()
      and exists (select 1 from public.announcements a where a.id = announcement_id
        and a.published_at is not null and a.event_starts_at > now()));
grant select, insert, delete on public.event_rsvps to authenticated;
