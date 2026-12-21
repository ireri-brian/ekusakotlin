create type public.notification_kind as enum (
    'announcement', 'announcement_comment', 'follow_request', 'follow_accepted', 'message', 'system'
);

create table public.notification_preferences (
    member_id uuid primary key references public.profiles(id) on delete cascade,
    push_enabled boolean not null default true,
    announcements_enabled boolean not null default true,
    social_enabled boolean not null default true,
    messages_enabled boolean not null default true,
    system_enabled boolean not null default true,
    quiet_hours_enabled boolean not null default false,
    quiet_start time not null default time '22:00',
    quiet_end time not null default time '07:00',
    timezone_name text not null default 'Africa/Nairobi',
    updated_at timestamptz not null default now()
);

create table public.device_push_installations (
    installation_id text primary key check (char_length(btrim(installation_id)) between 1 and 256),
    member_id uuid not null references public.profiles(id) on delete cascade,
    platform text not null default 'android' check (platform = 'android'),
    created_at timestamptz not null default now(),
    last_seen_at timestamptz not null default now()
);
create index device_push_installations_member_idx on public.device_push_installations(member_id, last_seen_at desc);

create table public.notifications (
    id uuid primary key default extensions.gen_random_uuid(),
    recipient_id uuid not null references public.profiles(id) on delete cascade,
    actor_id uuid references public.profiles(id) on delete set null,
    kind public.notification_kind not null,
    resource_type text,
    resource_id uuid,
    title text not null check (char_length(btrim(title)) between 1 and 150),
    body text not null default '' check (char_length(body) <= 500),
    dedupe_key text not null check (char_length(dedupe_key) between 1 and 180),
    created_at timestamptz not null default now(),
    read_at timestamptz,
    unique (recipient_id, dedupe_key)
);
create index notifications_inbox_idx on public.notifications(recipient_id, created_at desc, id desc);
create index notifications_unread_idx on public.notifications(recipient_id, created_at desc) where read_at is null;

create table public.notification_push_deliveries (
    id uuid primary key default extensions.gen_random_uuid(),
    notification_id uuid not null references public.notifications(id) on delete cascade,
    member_id uuid not null references public.profiles(id) on delete cascade,
    installation_id text not null references public.device_push_installations(installation_id) on delete cascade,
    available_at timestamptz not null default now(),
    claimed_at timestamptz,
    delivered_at timestamptz,
    failed_at timestamptz,
    attempt_count integer not null default 0 check (attempt_count >= 0),
    last_error text check (last_error is null or char_length(last_error) <= 1000),
    created_at timestamptz not null default now(),
    unique (notification_id, installation_id)
);
create index notification_push_pending_idx on public.notification_push_deliveries(available_at, created_at)
where delivered_at is null and failed_at is null;

create or replace function public.next_notification_push_time(target_member uuid, checked_at timestamptz)
returns timestamptz language plpgsql stable security definer
set search_path = ''
as $$
declare prefs public.notification_preferences%rowtype;
        local_checked timestamp;
        local_clock time;
        local_day timestamp;
        quiet_end_local timestamp;
begin
    select * into prefs from public.notification_preferences where member_id = target_member;
    if not found or not prefs.quiet_hours_enabled or prefs.quiet_start = prefs.quiet_end then
        return checked_at;
    end if;
    local_checked := checked_at at time zone prefs.timezone_name;
    local_clock := local_checked::time;
    local_day := date_trunc('day', local_checked);
    if prefs.quiet_start < prefs.quiet_end then
        if local_clock >= prefs.quiet_start and local_clock < prefs.quiet_end then
            quiet_end_local := local_day + (prefs.quiet_end - time '00:00');
        end if;
    elsif local_clock >= prefs.quiet_start then
        quiet_end_local := local_day + interval '1 day' + (prefs.quiet_end - time '00:00');
    elsif local_clock < prefs.quiet_end then
        quiet_end_local := local_day + (prefs.quiet_end - time '00:00');
    end if;
    if quiet_end_local is null then return checked_at; end if;
    return quiet_end_local at time zone prefs.timezone_name;
end;
$$;
revoke all on function public.next_notification_push_time(uuid, timestamptz) from public;

create or replace function public.enqueue_notification_push_delivery()
returns trigger language plpgsql security definer
set search_path = ''
as $$
declare push_allowed boolean;
begin
    select coalesce(p.push_enabled, true) and case
        when new.kind in ('announcement', 'announcement_comment') then coalesce(p.announcements_enabled, true)
        when new.kind = 'message' then coalesce(p.messages_enabled, true)
        when new.kind = 'system' then coalesce(p.system_enabled, true)
        else coalesce(p.social_enabled, true)
    end into push_allowed
    from (select 1) singleton
    left join public.notification_preferences p on p.member_id = new.recipient_id;
    if not push_allowed then return new; end if;
    insert into public.notification_push_deliveries(notification_id, member_id, installation_id, available_at)
    select new.id, new.recipient_id, i.installation_id, public.next_notification_push_time(new.recipient_id, now())
    from public.device_push_installations i where i.member_id = new.recipient_id
    on conflict (notification_id, installation_id) do nothing;
    return new;
end;
$$;
create trigger notifications_enqueue_push_delivery after insert on public.notifications
for each row execute function public.enqueue_notification_push_delivery();

create or replace function public.get_my_notification_preferences()
returns table (
    push_enabled boolean,
    announcements_enabled boolean,
    social_enabled boolean,
    messages_enabled boolean,
    system_enabled boolean,
    quiet_hours_enabled boolean,
    quiet_start time,
    quiet_end time,
    timezone_name text
)
language sql stable security definer set search_path = '' as $$
    select coalesce(p.push_enabled, true), coalesce(p.announcements_enabled, true),
           coalesce(p.social_enabled, true), coalesce(p.messages_enabled, true), coalesce(p.system_enabled, true),
           coalesce(p.quiet_hours_enabled, false), coalesce(p.quiet_start, time '22:00'),
           coalesce(p.quiet_end, time '07:00'), coalesce(p.timezone_name, 'Africa/Nairobi')
    from (select (select auth.uid()) as member_id) me
    left join public.notification_preferences p on p.member_id = me.member_id
    where me.member_id is not null;
$$;
revoke all on function public.get_my_notification_preferences() from public;
grant execute on function public.get_my_notification_preferences() to authenticated;

create or replace function public.save_my_notification_preferences(
    should_push boolean,
    announcements boolean,
    social boolean,
    messages boolean,
    system_notifications boolean,
    quiet_enabled boolean,
    quiet_from time,
    quiet_until time,
    timezone_code text
)
returns void language plpgsql security definer
set search_path = ''
as $$
begin
    if (select auth.uid()) is null or quiet_from is null or quiet_until is null
       or not exists (select 1 from pg_catalog.pg_timezone_names z where z.name = timezone_code) then
        raise exception 'Invalid notification preferences';
    end if;
    insert into public.notification_preferences(
        member_id, push_enabled, announcements_enabled, social_enabled, messages_enabled,
        system_enabled, quiet_hours_enabled, quiet_start, quiet_end, timezone_name, updated_at
    ) values (
        (select auth.uid()), should_push, announcements, social, messages,
        system_notifications, quiet_enabled, quiet_from, quiet_until, timezone_code, now()
    ) on conflict (member_id) do update set
        push_enabled = excluded.push_enabled,
        announcements_enabled = excluded.announcements_enabled,
        social_enabled = excluded.social_enabled,
        messages_enabled = excluded.messages_enabled,
        system_enabled = excluded.system_enabled,
        quiet_hours_enabled = excluded.quiet_hours_enabled,
        quiet_start = excluded.quiet_start,
        quiet_end = excluded.quiet_end,
        timezone_name = excluded.timezone_name,
        updated_at = now();
end;
$$;
revoke all on function public.save_my_notification_preferences(boolean, boolean, boolean, boolean, boolean, boolean, time, time, text) from public;
grant execute on function public.save_my_notification_preferences(boolean, boolean, boolean, boolean, boolean, boolean, time, time, text) to authenticated;

create or replace function public.register_push_installation(target_installation_id text)
returns void language plpgsql security definer
set search_path = ''
as $$
begin
    if (select auth.uid()) is null or target_installation_id is null
       or char_length(btrim(target_installation_id)) not between 1 and 256 then
        raise exception 'Invalid push installation';
    end if;
    delete from public.notification_push_deliveries d
    where d.installation_id = target_installation_id and d.member_id <> (select auth.uid());
    insert into public.device_push_installations(installation_id, member_id, last_seen_at)
    values (target_installation_id, (select auth.uid()), now())
    on conflict (installation_id) do update set member_id = excluded.member_id, last_seen_at = now();
    insert into public.notification_push_deliveries(notification_id, member_id, installation_id, available_at)
    select n.id, n.recipient_id, target_installation_id, public.next_notification_push_time(n.recipient_id, now())
    from public.notifications n
    where n.recipient_id = (select auth.uid()) and n.read_at is null and n.created_at >= now() - interval '7 days'
    on conflict (notification_id, installation_id) do nothing;
end;
$$;
revoke all on function public.register_push_installation(text) from public;
grant execute on function public.register_push_installation(text) to authenticated;

create or replace function public.unregister_push_installation(target_installation_id text)
returns void language sql security definer
set search_path = ''
as $$
    delete from public.device_push_installations d
    where d.installation_id = target_installation_id and d.member_id = (select auth.uid())
$$;
revoke all on function public.unregister_push_installation(text) from public;
grant execute on function public.unregister_push_installation(text) to authenticated;

create or replace function public.get_my_notifications(page_size integer default 60)
returns table (
    id uuid,
    kind public.notification_kind,
    actor_id uuid,
    resource_type text,
    resource_id uuid,
    title text,
    body text,
    created_at timestamptz,
    read_at timestamptz
)
language sql stable security definer set search_path = '' as $$
    select n.id, n.kind, n.actor_id, n.resource_type, n.resource_id, n.title, n.body, n.created_at, n.read_at
    from public.notifications n where n.recipient_id = (select auth.uid())
    order by n.created_at desc, n.id desc
    limit greatest(1, least(coalesce(page_size, 60), 100));
$$;
revoke all on function public.get_my_notifications(integer) from public;
grant execute on function public.get_my_notifications(integer) to authenticated;

create or replace function public.mark_notification_read(target_notification uuid)
returns void language sql security definer
set search_path = ''
as $$
    update public.notifications set read_at = coalesce(read_at, now())
    where id = target_notification and recipient_id = (select auth.uid())
$$;
revoke all on function public.mark_notification_read(uuid) from public;
grant execute on function public.mark_notification_read(uuid) to authenticated;

create or replace function public.mark_all_notifications_read()
returns void language sql security definer
set search_path = ''
as $$
    update public.notifications set read_at = now()
    where recipient_id = (select auth.uid()) and read_at is null
$$;

create or replace function public.claim_notification_push_deliveries(batch_size integer default 100)
returns table (
    delivery_id uuid,
    installation_id text,
    notification_id uuid,
    notification_title text,
    notification_body text,
    resource_type text,
    resource_id uuid
)
language plpgsql security definer
set search_path = ''
as $$
declare candidate record;
        current_preferences public.notification_preferences%rowtype;
        allowed boolean;
        available_time timestamptz;
begin
    update public.notification_push_deliveries d set failed_at = now(), claimed_at = null,
        last_error = 'Worker lease expired after final attempt'
    where d.delivered_at is null and d.failed_at is null and d.attempt_count >= 8
      and d.claimed_at < now() - interval '5 minutes';

    update public.announcement_push_outbox o set delivered_at = now()
    where o.delivered_at is null and not exists (
        select 1 from public.notification_push_deliveries d
        join public.notifications n on n.id = d.notification_id
        where n.kind = 'announcement' and n.resource_type = 'announcement'
          and n.resource_id = o.announcement_id and d.delivered_at is null and d.failed_at is null
    );

    for candidate in
        select d.id, d.notification_id, d.member_id, d.installation_id,
               n.kind, n.title, n.body, n.resource_type, n.resource_id, n.read_at
        from public.notification_push_deliveries d
        join public.notifications n on n.id = d.notification_id and n.recipient_id = d.member_id
        join public.device_push_installations i on i.installation_id = d.installation_id and i.member_id = d.member_id
        where d.delivered_at is null and d.failed_at is null and d.available_at <= now()
          and (d.claimed_at is null or d.claimed_at < now() - interval '5 minutes') and d.attempt_count < 8
        order by d.available_at, d.created_at
        limit greatest(1, least(coalesce(batch_size, 100), 500))
        for update of d skip locked
    loop
        if candidate.read_at is not null then
            update public.notification_push_deliveries set failed_at = now(), last_error = 'Notification was already read'
            where id = candidate.id;
            continue;
        end if;
        select * into current_preferences from public.notification_preferences p where p.member_id = candidate.member_id;
        allowed := coalesce(current_preferences.push_enabled, true) and case
            when candidate.kind in ('announcement', 'announcement_comment') then coalesce(current_preferences.announcements_enabled, true)
            when candidate.kind = 'message' then coalesce(current_preferences.messages_enabled, true)
            when candidate.kind = 'system' then coalesce(current_preferences.system_enabled, true)
            else coalesce(current_preferences.social_enabled, true)
        end;
        if not allowed then
            update public.notification_push_deliveries set failed_at = now(), last_error = 'Disabled in notification preferences'
            where id = candidate.id;
            continue;
        end if;
        available_time := public.next_notification_push_time(candidate.member_id, now());
        if available_time > now() + interval '1 second' then
            update public.notification_push_deliveries set available_at = available_time, claimed_at = null where id = candidate.id;
            continue;
        end if;
        update public.notification_push_deliveries d set claimed_at = now(), attempt_count = d.attempt_count + 1
        where d.id = candidate.id;
        delivery_id := candidate.id;
        installation_id := candidate.installation_id;
        notification_id := candidate.notification_id;
        notification_title := candidate.title;
        notification_body := candidate.body;
        resource_type := candidate.resource_type;
        resource_id := candidate.resource_id;
        return next;
    end loop;
end;
$$;
revoke all on function public.claim_notification_push_deliveries(integer) from public, anon, authenticated;
grant execute on function public.claim_notification_push_deliveries(integer) to service_role;

create or replace function public.complete_notification_push_delivery(target_delivery uuid, was_delivered boolean, failure_text text default null)
returns void language plpgsql security definer
set search_path = ''
as $$
declare target_announcement uuid;
begin
    update public.notification_push_deliveries d set
        delivered_at = case when was_delivered then now() else d.delivered_at end,
        failed_at = case when not was_delivered and d.attempt_count >= 8 then now() else d.failed_at end,
        available_at = case when not was_delivered and d.attempt_count < 8
            then now() + make_interval(secs => least(3600, (30 * power(2::numeric, least(d.attempt_count, 7)))::integer)) else d.available_at end,
        claimed_at = null,
        last_error = case when was_delivered then null else left(coalesce(failure_text, 'FCM send failed'), 1000) end
    where d.id = target_delivery and d.claimed_at is not null and d.delivered_at is null and d.failed_at is null;
    select n.resource_id into target_announcement
    from public.notification_push_deliveries d join public.notifications n on n.id = d.notification_id
    where d.id = target_delivery and n.kind = 'announcement' and n.resource_type = 'announcement';
    if target_announcement is not null then
        update public.announcement_push_outbox o set delivered_at = now()
        where o.announcement_id = target_announcement and o.delivered_at is null
          and not exists (
            select 1 from public.notification_push_deliveries pending
            join public.notifications pending_notification on pending_notification.id = pending.notification_id
            where pending_notification.kind = 'announcement' and pending_notification.resource_id = target_announcement
              and pending.delivered_at is null and pending.failed_at is null
          );
    end if;
end;
$$;
revoke all on function public.complete_notification_push_delivery(uuid, boolean, text) from public, anon, authenticated;
grant execute on function public.complete_notification_push_delivery(uuid, boolean, text) to service_role;

-- Replace the announcement outbox handler with fan-out to in-app inbox rows.
create or replace function public.enqueue_announcement_push()
returns trigger language plpgsql security definer
set search_path = ''
as $$
declare outbox_id uuid;
begin
    if (tg_op = 'INSERT' and new.published_at is not null)
       or (tg_op = 'UPDATE' and old.published_at is null and new.published_at is not null) then
        insert into public.announcement_push_outbox(announcement_id) values (new.id) returning id into outbox_id;
        insert into public.notifications(recipient_id, actor_id, kind, resource_type, resource_id, title, body, dedupe_key)
        select p.id, new.publisher_id, 'announcement', 'announcement', new.id, new.title,
               left(new.body, 500), 'announcement:' || new.id::text
        from public.profiles p where p.id <> new.publisher_id
        on conflict (recipient_id, dedupe_key) do nothing;
        if not exists (
            select 1 from public.notification_push_deliveries d
            join public.notifications n on n.id = d.notification_id
            where n.kind = 'announcement' and n.resource_id = new.id and d.delivered_at is null and d.failed_at is null
        ) then
            update public.announcement_push_outbox set delivered_at = now() where id = outbox_id;
        end if;
        if tg_op = 'UPDATE' and old.scheduled_for is not null then
            insert into public.admin_audit_logs(actor_id, action, resource_type, resource_id, details)
            values (new.publisher_id, 'announcement.published_scheduled', 'announcement', new.id, '{}'::jsonb);
        end if;
    end if;
    return new;
end;
$$;

create or replace function public.create_announcement_comment_notification()
returns trigger language plpgsql security definer
set search_path = ''
as $$
declare publisher uuid;
begin
    select a.publisher_id into publisher from public.announcements a where a.id = new.announcement_id
      and a.published_at is not null and a.removed_at is null;
    if publisher is not null and publisher <> new.author_id then
        insert into public.notifications(recipient_id, actor_id, kind, resource_type, resource_id, title, body, dedupe_key)
        select publisher, new.author_id, 'announcement_comment', 'announcement', new.announcement_id,
               coalesce(p.full_name, 'A member') || ' commented on your announcement', left(new.body, 500),
               'announcement-comment:' || new.id::text
        from (select 1) singleton left join public.profiles p on p.id = new.author_id
        on conflict (recipient_id, dedupe_key) do nothing;
    end if;
    return new;
end;
$$;
create trigger announcement_comment_notification after insert on public.announcement_comments
for each row execute function public.create_announcement_comment_notification();

create or replace function public.create_follow_notification()
returns trigger language plpgsql security definer
set search_path = ''
as $$
declare notification_recipient uuid;
        notification_actor uuid;
        notification_type public.notification_kind;
        notification_title text;
        notification_key text;
begin
    if tg_op = 'INSERT' and new.state = 'pending' then
        notification_recipient := new.followed_id;
        notification_actor := new.follower_id;
        notification_type := 'follow_request';
        notification_key := 'follow-request:' || new.follower_id::text || ':' || new.followed_id::text || ':' || new.created_at::text;
        select coalesce(p.full_name, 'A member') || ' requested to follow you' into notification_title
        from public.profiles p where p.id = notification_actor;
    elsif tg_op = 'UPDATE' and old.state = 'pending' and new.state = 'accepted' then
        notification_recipient := new.follower_id;
        notification_actor := new.followed_id;
        notification_type := 'follow_accepted';
        notification_key := 'follow-accepted:' || new.follower_id::text || ':' || new.followed_id::text || ':' || new.created_at::text;
        select coalesce(p.full_name, 'A member') || ' accepted your follow request' into notification_title
        from public.profiles p where p.id = notification_actor;
    else
        return new;
    end if;
    insert into public.notifications(recipient_id, actor_id, kind, resource_type, resource_id, title, body, dedupe_key)
    values (notification_recipient, notification_actor, notification_type, 'member', notification_actor,
        notification_title, '', notification_key)
    on conflict (recipient_id, dedupe_key) do nothing;
    return new;
end;
$$;
create trigger follow_notification after insert or update on public.follows
for each row execute function public.create_follow_notification();

create or replace function public.create_message_notification()
returns trigger language plpgsql security definer
set search_path = ''
as $$
begin
    insert into public.notifications(recipient_id, actor_id, kind, resource_type, resource_id, title, body, dedupe_key)
    select cm.member_id, new.sender_id, 'message', 'conversation', new.conversation_id,
           coalesce(p.full_name, 'A member') || ' sent you a message', 'Open EKUSApp to read the message.',
           'message:' || new.id::text || ':' || cm.member_id::text
    from public.conversation_members cm
    left join public.profiles p on p.id = new.sender_id
    where cm.conversation_id = new.conversation_id and cm.left_at is null and cm.member_id <> new.sender_id
      and new.deleted_for_everyone_at is null
    on conflict (recipient_id, dedupe_key) do nothing;
    return new;
end;
$$;
create trigger message_notification after insert on public.messages
for each row execute function public.create_message_notification();

alter table public.notification_preferences enable row level security;
alter table public.device_push_installations enable row level security;
alter table public.notifications enable row level security;
alter table public.notification_push_deliveries enable row level security;

create policy notification_preferences_read_own on public.notification_preferences for select to authenticated
using (member_id = (select auth.uid()));
create policy notifications_read_own on public.notifications for select to authenticated
using (recipient_id = (select auth.uid()));

grant select on public.notification_preferences, public.notifications to authenticated;
-- Notification writes, device identifiers, push deliveries, and delivery claims use scoped RPCs/triggers.
revoke all on function public.mark_all_notifications_read() from public;
grant execute on function public.mark_all_notifications_read() to authenticated;
