create type public.announcement_category as enum ('general', 'events', 'important_notices', 'welfare', 'opportunities');

insert into public.permissions(code, description)
values ('announcement.readership', 'Inspect which members have viewed official announcements')
on conflict (code) do nothing;
insert into public.role_permissions(role_id, permission_id)
select r.id, p.id from public.roles r cross join public.permissions p
where r.code in ('super_admin', 'admin') and p.code = 'announcement.readership'
on conflict do nothing;

create table public.announcements (
    id uuid primary key default extensions.gen_random_uuid(),
    publisher_id uuid not null references public.profiles(id) on delete restrict,
    category public.announcement_category not null default 'general',
    title text not null check (char_length(btrim(title)) between 3 and 150),
    body text not null check (char_length(btrim(body)) between 1 and 12000),
    event_starts_at timestamptz,
    event_location text check (event_location is null or char_length(event_location) <= 200),
    scheduled_for timestamptz,
    published_at timestamptz,
    pinned_at timestamptz,
    pinned_by uuid references public.profiles(id) on delete set null,
    removed_at timestamptz,
    removed_by uuid references public.profiles(id) on delete set null,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    check (event_location is null or event_starts_at is not null),
    check (pinned_at is null or pinned_by is not null)
);
create index announcements_publication_idx on public.announcements(published_at desc, id desc)
where published_at is not null and removed_at is null;
create index announcements_schedule_idx on public.announcements(scheduled_for)
where published_at is null and removed_at is null;

create table public.announcement_comments (
    id uuid primary key default extensions.gen_random_uuid(),
    announcement_id uuid not null references public.announcements(id) on delete cascade,
    author_id uuid not null references public.profiles(id) on delete cascade,
    body text not null check (char_length(btrim(body)) between 1 and 1000),
    created_at timestamptz not null default now()
);
create index announcement_comments_order_idx on public.announcement_comments(announcement_id, created_at, id);

create table public.announcement_views (
    announcement_id uuid not null references public.announcements(id) on delete cascade,
    member_id uuid not null references public.profiles(id) on delete cascade,
    first_viewed_at timestamptz not null default now(),
    primary key (announcement_id, member_id)
);

create table public.announcement_attachments (
    id uuid primary key default extensions.gen_random_uuid(),
    announcement_id uuid not null references public.announcements(id) on delete cascade,
    object_key text not null unique,
    media_type text not null,
    byte_length bigint not null check (byte_length > 0),
    created_at timestamptz not null default now()
);

create table public.announcement_push_outbox (
    id uuid primary key default extensions.gen_random_uuid(),
    announcement_id uuid not null references public.announcements(id) on delete cascade,
    created_at timestamptz not null default now(),
    claimed_at timestamptz,
    delivered_at timestamptz,
    attempt_count integer not null default 0,
    last_error text
);
create index announcement_outbox_pending_idx on public.announcement_push_outbox(created_at)
where delivered_at is null;

create table public.admin_audit_logs (
    id uuid primary key default extensions.gen_random_uuid(),
    actor_id uuid references public.profiles(id) on delete set null,
    action text not null,
    resource_type text not null,
    resource_id uuid,
    details jsonb not null default '{}'::jsonb,
    created_at timestamptz not null default now()
);
create index admin_audit_time_idx on public.admin_audit_logs(created_at desc);

create or replace function public.create_announcement(
    announcement_title text,
    announcement_body text,
    category_code text,
    schedule_time timestamptz default null,
    event_time timestamptz default null,
    location_text text default null
)
returns uuid language plpgsql security definer
set search_path = ''
as $$
declare new_id uuid;
begin
    if (select auth.uid()) is null or not public.has_permission('announcement.publish') then
        raise exception 'Not authorized to publish announcements' using errcode = '42501';
    end if;
    insert into public.announcements(publisher_id, title, body, category, scheduled_for, event_starts_at, event_location, published_at)
    values ((select auth.uid()), btrim(announcement_title), btrim(announcement_body), category_code::public.announcement_category,
        schedule_time, event_time, nullif(btrim(location_text), ''),
        case when schedule_time is null or schedule_time <= now() then now() else null end)
    returning id into new_id;
    insert into public.admin_audit_logs(actor_id, action, resource_type, resource_id, details)
    values ((select auth.uid()), case when schedule_time is null or schedule_time <= now() then 'announcement.published' else 'announcement.scheduled' end,
        'announcement', new_id, jsonb_build_object('category', category_code));
    return new_id;
end;
$$;
revoke all on function public.create_announcement(text, text, text, timestamptz, timestamptz, text) from public;
grant execute on function public.create_announcement(text, text, text, timestamptz, timestamptz, text) to authenticated;

create or replace function public.edit_announcement(target_id uuid, announcement_title text, announcement_body text, category_code text)
returns void language plpgsql security definer
set search_path = ''
as $$
begin
    if (select auth.uid()) is null or not public.has_permission('announcement.publish') then
        raise exception 'Not authorized to edit announcements' using errcode = '42501';
    end if;
    update public.announcements set title = btrim(announcement_title), body = btrim(announcement_body),
        category = category_code::public.announcement_category, updated_at = now()
    where id = target_id and removed_at is null;
    if not found then raise exception 'Announcement not found'; end if;
    insert into public.admin_audit_logs(actor_id, action, resource_type, resource_id, details)
    values ((select auth.uid()), 'announcement.edited', 'announcement', target_id, jsonb_build_object('category', category_code));
end;
$$;
revoke all on function public.edit_announcement(uuid, text, text, text) from public;
grant execute on function public.edit_announcement(uuid, text, text, text) to authenticated;

create or replace function public.set_announcement_pinned(target_id uuid, should_pin boolean)
returns void language plpgsql security definer
set search_path = ''
as $$
begin
    if (select auth.uid()) is null or not public.has_permission('announcement.pin') then
        raise exception 'Not authorized to pin announcements' using errcode = '42501';
    end if;
    update public.announcements set pinned_at = case when should_pin then now() else null end,
        pinned_by = case when should_pin then (select auth.uid()) else null end, updated_at = now()
    where id = target_id and published_at is not null and removed_at is null;
    if not found then raise exception 'Published announcement not found'; end if;
    insert into public.admin_audit_logs(actor_id, action, resource_type, resource_id, details)
    values ((select auth.uid()), case when should_pin then 'announcement.pinned' else 'announcement.unpinned' end,
        'announcement', target_id, '{}'::jsonb);
end;
$$;
revoke all on function public.set_announcement_pinned(uuid, boolean) from public;
grant execute on function public.set_announcement_pinned(uuid, boolean) to authenticated;

create or replace function public.remove_announcement(target_id uuid, removal_note text)
returns void language plpgsql security definer
set search_path = ''
as $$
begin
    if (select auth.uid()) is null or not public.has_permission('announcement.publish') then
        raise exception 'Not authorized to remove announcements' using errcode = '42501';
    end if;
    update public.announcements set removed_at = now(), removed_by = (select auth.uid()), updated_at = now()
    where id = target_id and removed_at is null;
    if not found then raise exception 'Announcement not found'; end if;
    insert into public.admin_audit_logs(actor_id, action, resource_type, resource_id, details)
    values ((select auth.uid()), 'announcement.removed', 'announcement', target_id,
        jsonb_build_object('reason', left(coalesce(removal_note, ''), 500)));
end;
$$;
revoke all on function public.remove_announcement(uuid, text) from public;
grant execute on function public.remove_announcement(uuid, text) to authenticated;

create or replace function public.publish_due_announcements()
returns integer language plpgsql security definer
set search_path = ''
as $$
declare published_count integer;
begin
    update public.announcements set published_at = now(), updated_at = now()
    where published_at is null and removed_at is null and scheduled_for is not null and scheduled_for <= now();
    get diagnostics published_count = row_count;
    return published_count;
end;
$$;
revoke all on function public.publish_due_announcements() from public, anon, authenticated;
create extension if not exists pg_cron;
select cron.schedule('ekusapp-publish-due-announcements', '* * * * *', 'select public.publish_due_announcements();');

create or replace function public.enqueue_announcement_push()
returns trigger language plpgsql security definer
set search_path = ''
as $$
begin
    if (tg_op = 'INSERT' and new.published_at is not null)
       or (tg_op = 'UPDATE' and old.published_at is null and new.published_at is not null) then
        insert into public.announcement_push_outbox(announcement_id) values (new.id);
        if tg_op = 'UPDATE' and old.scheduled_for is not null then
            insert into public.admin_audit_logs(actor_id, action, resource_type, resource_id, details)
            values (new.publisher_id, 'announcement.published_scheduled', 'announcement', new.id, '{}'::jsonb);
        end if;
    end if;
    return new;
end;
$$;
create trigger announcement_published_enqueue_push
after insert or update on public.announcements
for each row
execute function public.enqueue_announcement_push();

alter table public.announcements enable row level security;
alter table public.announcement_comments enable row level security;
alter table public.announcement_views enable row level security;
alter table public.announcement_attachments enable row level security;
alter table public.announcement_push_outbox enable row level security;
alter table public.admin_audit_logs enable row level security;

create policy announcements_read_published on public.announcements for select to authenticated
using ((published_at is not null and removed_at is null) or publisher_id = (select auth.uid()) or (select public.has_permission('announcement.publish')));
create policy announcement_comments_read on public.announcement_comments for select to authenticated
using (exists (select 1 from public.announcements a where a.id = announcement_id and a.published_at is not null and a.removed_at is null));
create policy announcement_comments_add on public.announcement_comments for insert to authenticated
with check (author_id = (select auth.uid()) and exists (select 1 from public.announcements a
  where a.id = announcement_id and a.published_at is not null and a.removed_at is null));
create policy announcement_comments_delete_own_or_publisher on public.announcement_comments for delete to authenticated
using (author_id = (select auth.uid()) or exists (select 1 from public.announcements a
  where a.id = announcement_id and (a.publisher_id = (select auth.uid()) or (select public.has_permission('announcement.publish')))));
create policy announcement_views_read_own_or_authorized on public.announcement_views for select to authenticated
using (member_id = (select auth.uid()) or (select public.has_permission('announcement.readership')));
create policy announcement_views_insert_self on public.announcement_views for insert to authenticated
with check (member_id = (select auth.uid()) and exists (select 1 from public.announcements a
  where a.id = announcement_id and a.published_at is not null and a.removed_at is null));
create policy announcement_attachments_read_published on public.announcement_attachments for select to authenticated
using (exists (select 1 from public.announcements a where a.id = announcement_id and a.published_at is not null and a.removed_at is null));
create policy admin_audit_logs_read on public.admin_audit_logs for select to authenticated
using ((select public.has_permission('audit.read')));

grant select on public.announcements, public.announcement_comments, public.announcement_views, public.announcement_attachments to authenticated;
grant insert (announcement_id, author_id, body) on public.announcement_comments to authenticated;
grant delete on public.announcement_comments to authenticated;
grant select, insert on public.announcement_views to authenticated;
grant select on public.admin_audit_logs to authenticated;
-- Outbox writes and reads are reserved for trusted backend workers (service role).

create or replace function public.get_announcement_permissions()
returns table (can_publish boolean, can_pin boolean, can_readership boolean)
language sql stable security invoker set search_path = '' as $$
    select public.has_permission('announcement.publish'), public.has_permission('announcement.pin'),
           public.has_permission('announcement.readership')
$$;
revoke all on function public.get_announcement_permissions() from public;
grant execute on function public.get_announcement_permissions() to authenticated;

create or replace function public.get_announcements(page_size integer default 50)
returns table (
    id uuid,
    publisher_id uuid,
    category public.announcement_category,
    title text,
    body text,
    event_starts_at timestamptz,
    event_location text,
    scheduled_for timestamptz,
    published_at timestamptz,
    pinned_at timestamptz,
    comment_count bigint,
    viewer_has_read boolean
)
language sql stable security invoker set search_path = '' as $$
    select a.id, a.publisher_id, a.category, a.title, a.body, a.event_starts_at, a.event_location,
           a.scheduled_for, a.published_at, a.pinned_at,
           (select count(*) from public.announcement_comments c where c.announcement_id = a.id),
           exists (select 1 from public.announcement_views v where v.announcement_id = a.id and v.member_id = (select auth.uid()))
    from public.announcements a
    where a.removed_at is null and (a.published_at is not null or a.publisher_id = (select auth.uid())
      or (select public.has_permission('announcement.publish')))
    order by (a.pinned_at is not null) desc, a.pinned_at desc nulls last, a.published_at desc nulls last, a.id desc
    limit greatest(1, least(coalesce(page_size, 50), 100));
$$;
revoke all on function public.get_announcements(integer) from public;
grant execute on function public.get_announcements(integer) to authenticated;

create or replace function public.get_announcement_readership(target_id uuid)
returns table (member_id uuid, username text, full_name text, first_viewed_at timestamptz)
language sql stable security definer
set search_path = ''
as $$
    select v.member_id, p.username, p.full_name, v.first_viewed_at
    from public.announcement_views v join public.profiles p on p.id = v.member_id
    where v.announcement_id = target_id and (select auth.uid()) is not null
      and (select public.has_permission('announcement.readership'))
    order by v.first_viewed_at desc;
$$;
revoke all on function public.get_announcement_readership(uuid) from public;
grant execute on function public.get_announcement_readership(uuid) to authenticated;
