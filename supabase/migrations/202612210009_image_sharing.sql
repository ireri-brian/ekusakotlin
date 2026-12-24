-- Image records are created by the media service after the upload completes.
create table public.image_assets (
    object_key text primary key,
    owner_id uuid not null references public.profiles(id) on delete cascade,
    content_type text not null check (content_type in ('image/jpeg', 'image/png', 'image/webp')),
    byte_length integer not null check (byte_length between 1 and 4194304),
    created_at timestamptz not null default now()
);
alter table public.image_assets enable row level security;
revoke all on public.image_assets from anon, authenticated;
grant all on public.image_assets to service_role;

alter table public.posts add column image_object_key text references public.image_assets(object_key);

create table public.image_statuses (
    id uuid primary key default extensions.gen_random_uuid(),
    author_id uuid not null references public.profiles(id) on delete cascade,
    image_object_key text not null references public.image_assets(object_key),
    created_at timestamptz not null default now(),
    expires_at timestamptz not null default (now() + interval '24 hours')
);
alter table public.image_statuses enable row level security;
create policy image_statuses_read on public.image_statuses for select to authenticated using (
    expires_at > now() and (author_id = (select auth.uid()) or exists (
        select 1 from public.profiles p where p.id = author_id and (p.visibility = 'public' or exists (
            select 1 from public.follows f where f.follower_id = (select auth.uid()) and f.followed_id = author_id and f.state = 'accepted'
        ))
    ))
);
create policy image_statuses_create on public.image_statuses for insert to authenticated with check (
    author_id = (select auth.uid()) and (select public.current_member_is_active())
);
grant select on public.image_statuses to authenticated;
grant insert (author_id, image_object_key) on public.image_statuses to authenticated;

create or replace function public.check_owned_image() returns trigger
language plpgsql security definer set search_path = '' as $$
declare image_key text; owner uuid;
begin
    if tg_table_name = 'profiles' then image_key := new.avatar_object_key; owner := new.id;
    else image_key := new.image_object_key; owner := new.author_id; end if;
    if image_key is not null and not exists (
        select 1 from public.image_assets a where a.object_key = image_key and a.owner_id = owner
    ) then raise exception 'Image does not belong to this member'; end if;
    return new;
end;
$$;
revoke all on function public.check_owned_image() from public;
create trigger profiles_check_image before update of avatar_object_key on public.profiles for each row execute function public.check_owned_image();
create trigger posts_check_image before insert or update of image_object_key on public.posts for each row execute function public.check_owned_image();
create trigger statuses_check_image before insert on public.image_statuses for each row execute function public.check_owned_image();
grant insert (image_object_key) on public.posts to authenticated;

create or replace function public.send_image_message(target_conversation uuid, image_key text, reply_id uuid default null)
returns uuid language plpgsql security definer set search_path = '' as $$
declare message_id uuid; actor uuid := auth.uid();
begin
    if actor is null or not public.can_send_message(target_conversation) or not exists (
        select 1 from public.image_assets a where a.object_key = image_key and a.owner_id = actor
    ) or (reply_id is not null and not exists (
        select 1 from public.messages m where m.id = reply_id and m.conversation_id = target_conversation
    )) then raise exception 'Image message unavailable'; end if;
    insert into public.messages(conversation_id, sender_id, kind, body, reply_to)
    values (target_conversation, actor, 'photo', '', reply_id) returning id into message_id;
    insert into public.message_attachments(message_id, object_key, media_type, byte_length)
    select message_id, a.object_key, a.content_type, a.byte_length from public.image_assets a where a.object_key = image_key;
    return message_id;
end;
$$;
revoke all on function public.send_image_message(uuid, text, uuid) from public;
grant execute on function public.send_image_message(uuid, text, uuid) to authenticated;

create or replace function public.can_read_image(image_key text) returns boolean
language sql stable security definer set search_path = '' as $$
    select auth.uid() is not null and (
        exists (select 1 from public.image_assets a where a.object_key = image_key and a.owner_id = auth.uid())
        or exists (select 1 from public.profiles p where p.avatar_object_key = image_key and (
            p.visibility = 'public' or exists (select 1 from public.follows f where f.follower_id = auth.uid() and f.followed_id = p.id and f.state = 'accepted')))
        or exists (select 1 from public.posts p where p.image_object_key = image_key and public.can_view_post(p.id) and p.moderation_state = 'visible')
        or exists (select 1 from public.message_attachments a join public.messages m on m.id = a.message_id
            where a.object_key = image_key and m.deleted_for_everyone_at is null and public.is_conversation_member(m.conversation_id))
        or exists (select 1 from public.announcement_attachments a join public.announcements n on n.id = a.announcement_id
            where a.object_key = image_key and n.removed_at is null and (n.published_at is not null or public.has_permission('announcement.publish')))
        or exists (select 1 from public.image_statuses s join public.profiles p on p.id = s.author_id
            where s.image_object_key = image_key and s.expires_at > now() and (p.visibility = 'public' or exists (
                select 1 from public.follows f where f.follower_id = auth.uid() and f.followed_id = p.id and f.state = 'accepted')))
    );
$$;
revoke all on function public.can_read_image(text) from public;
grant execute on function public.can_read_image(text) to authenticated;

create or replace function public.get_image_links(target_kind text, target_ids uuid[])
returns table(target_id uuid, object_key text) language sql stable security definer set search_path = '' as $$
    select p.id, p.image_object_key from public.posts p
      where target_kind = 'post' and p.id = any(target_ids) and p.image_object_key is not null and public.can_read_image(p.image_object_key)
    union all select p.id, p.avatar_object_key from public.profiles p
      where target_kind = 'profile' and p.id = any(target_ids) and p.avatar_object_key is not null and public.can_read_image(p.avatar_object_key)
    union all select a.message_id, a.object_key from public.message_attachments a
      where target_kind = 'message' and a.message_id = any(target_ids) and public.can_read_image(a.object_key)
    union all select a.announcement_id, a.object_key from public.announcement_attachments a
      where target_kind = 'announcement' and a.announcement_id = any(target_ids) and public.can_read_image(a.object_key);
$$;
revoke all on function public.get_image_links(text, uuid[]) from public;
grant execute on function public.get_image_links(text, uuid[]) to authenticated;

create or replace function public.get_image_statuses()
returns table(id uuid, author_id uuid, full_name text, image_object_key text, created_at timestamptz)
language sql stable security invoker set search_path = '' as $$
    select s.id, s.author_id, p.full_name, s.image_object_key, s.created_at
    from public.image_statuses s join public.profiles p on p.id = s.author_id
    where s.expires_at > now() order by s.created_at desc limit 50;
$$;
revoke all on function public.get_image_statuses() from public;
grant execute on function public.get_image_statuses() to authenticated;

create or replace function public.attach_announcement_image(target_id uuid, image_key text) returns void
language plpgsql security definer set search_path = '' as $$
begin
    if auth.uid() is null or not public.has_permission('announcement.publish') or not exists (
        select 1 from public.announcements n where n.id = target_id and n.publisher_id = auth.uid() and n.removed_at is null
    ) or not exists (select 1 from public.image_assets a where a.object_key = image_key and a.owner_id = auth.uid()) then
        raise exception 'Cannot attach image';
    end if;
    insert into public.announcement_attachments(announcement_id, object_key, media_type, byte_length)
    select target_id, a.object_key, a.content_type, a.byte_length from public.image_assets a where a.object_key = image_key;
end;
$$;
revoke all on function public.attach_announcement_image(uuid, text) from public;
grant execute on function public.attach_announcement_image(uuid, text) to authenticated;

create or replace function public.create_image_announcement(
    announcement_title text, announcement_body text, category_code text, schedule_time timestamptz,
    event_time timestamptz, location_text text, image_key text
) returns uuid language plpgsql security definer set search_path = '' as $$
declare new_id uuid;
begin
    new_id := public.create_announcement(announcement_title, announcement_body, category_code, schedule_time, event_time, location_text);
    perform public.attach_announcement_image(new_id, image_key);
    return new_id;
end;
$$;
revoke all on function public.create_image_announcement(text, text, text, timestamptz, timestamptz, text, text) from public;
grant execute on function public.create_image_announcement(text, text, text, timestamptz, timestamptz, text, text) to authenticated;
