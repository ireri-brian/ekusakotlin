alter table public.messages add column expires_at timestamptz;
alter table public.messages add column view_once boolean not null default false;
alter table public.messages add constraint view_once_photo check (not view_once or kind = 'photo');

create table public.message_photo_views (
    message_id uuid not null references public.messages(id) on delete cascade,
    member_id uuid not null references public.profiles(id) on delete cascade,
    opened_at timestamptz not null default now(),
    primary key (message_id, member_id)
);
alter table public.message_photo_views enable row level security;
revoke all on public.message_photo_views from anon, authenticated;

create or replace function public.send_private_message(target_conversation uuid, message_body text,
    reply_id uuid default null, lifetime_seconds integer default null, image_key text default null, open_once boolean default false)
returns uuid language plpgsql security definer set search_path = '' as $$
declare actor uuid := auth.uid(); new_id uuid;
begin
    if actor is null or not public.can_send_message(target_conversation)
       or (lifetime_seconds is not null and lifetime_seconds not in (86400, 604800, 7776000))
       or (reply_id is not null and not public.is_reply_in_conversation(reply_id, target_conversation))
       or (open_once and image_key is null) then raise exception 'Message unavailable'; end if;
    if image_key is null then
        if char_length(btrim(message_body)) not between 1 and 6000 or message_body is null then raise exception 'Enter a message'; end if;
    elsif not exists (select 1 from public.image_assets a where a.object_key = image_key and a.owner_id = actor) then
        raise exception 'Image unavailable';
    end if;
    insert into public.messages(conversation_id, sender_id, kind, body, reply_to, expires_at, view_once)
    values (target_conversation, actor, case when image_key is null then 'text'::public.message_kind else 'photo'::public.message_kind end,
        case when image_key is null then btrim(message_body) else '' end, reply_id,
        case when lifetime_seconds is null then null else now() + make_interval(secs => lifetime_seconds) end, open_once)
    returning id into new_id;
    if image_key is not null then
        insert into public.message_attachments(message_id, object_key, media_type, byte_length)
        select new_id, a.object_key, a.content_type, a.byte_length from public.image_assets a where a.object_key = image_key;
    end if;
    return new_id;
end;
$$;
revoke all on function public.send_private_message(uuid,text,uuid,integer,text,boolean) from public;
grant execute on function public.send_private_message(uuid,text,uuid,integer,text,boolean) to authenticated;

create or replace function public.claim_once_photo(target_message uuid) returns text
language plpgsql security definer set search_path = '' as $$
declare actor uuid := auth.uid(); image_key text;
begin
    if actor is null then return null; end if;
    select a.object_key into image_key from public.messages m join public.message_attachments a on a.message_id = m.id
    where m.id = target_message and m.view_once and m.sender_id <> actor and m.deleted_for_everyone_at is null
      and (m.expires_at is null or m.expires_at > now()) and public.is_conversation_member(m.conversation_id);
    if image_key is null then return null; end if;
    insert into public.message_photo_views(message_id, member_id) values (target_message, actor)
    on conflict do nothing;
    if not found then return null; end if;
    return image_key;
end;
$$;
revoke all on function public.claim_once_photo(uuid) from public;
grant execute on function public.claim_once_photo(uuid) to authenticated;

-- A normal image request must never bypass the one-time claim.
create or replace function public.can_read_chat_image(image_key text) returns boolean
language sql stable security definer set search_path = '' as $$
    select public.can_read_image(image_key) and not exists (
        select 1 from public.message_attachments a join public.messages m on m.id = a.message_id
        where a.object_key = image_key and (m.view_once or m.deleted_for_everyone_at is not null
          or (m.expires_at is not null and m.expires_at <= now()))
    );
$$;
revoke all on function public.can_read_chat_image(text) from public;
grant execute on function public.can_read_chat_image(text) to authenticated;

drop policy messages_member_read on public.messages;
create policy messages_member_read on public.messages for select to authenticated using (
    public.is_conversation_member(conversation_id) and (expires_at is null or expires_at > now())
);

create or replace function public.get_chat_message_privacy(target_conversation uuid)
returns table(id uuid, expires_at timestamptz, view_once boolean, opened boolean)
language sql stable security definer set search_path = '' as $$
    select m.id, m.expires_at, m.view_once, exists (
        select 1 from public.message_photo_views v where v.message_id = m.id and v.member_id = auth.uid()
    ) from public.messages m where m.conversation_id = target_conversation
      and public.is_conversation_member(target_conversation) and (m.expires_at is null or m.expires_at > now());
$$;
revoke all on function public.get_chat_message_privacy(uuid) from public;
grant execute on function public.get_chat_message_privacy(uuid) to authenticated;

create or replace function public.get_conversation_messages(target_conversation uuid,
    before_time timestamptz default null, before_id uuid default null, page_size integer default 80)
returns table(id uuid, conversation_id uuid, sender_id uuid, kind public.message_kind, body text,
    reply_to uuid, sent_at timestamptz, edited_at timestamptz, deleted_for_everyone_at timestamptz,
    sender_name text, sender_username text)
language sql stable security definer set search_path = '' as $$
    select m.id, m.conversation_id, m.sender_id, m.kind,
        case when m.deleted_for_everyone_at is null then m.body else '' end,
        m.reply_to, m.sent_at, m.edited_at, m.deleted_for_everyone_at, coalesce(p.full_name, 'EKUSA member'), coalesce(p.username, '')
    from (
        select source.* from public.messages source where source.conversation_id = target_conversation
          and (source.expires_at is null or source.expires_at > now())
          and (before_time is null or source.sent_at < before_time or (source.sent_at = before_time and source.id < before_id))
        order by source.sent_at desc, source.id desc limit greatest(1, least(coalesce(page_size, 80), 100))
    ) m join public.profiles p on p.id = m.sender_id
    where public.is_conversation_member(target_conversation) order by m.sent_at, m.id;
$$;
revoke all on function public.get_conversation_messages(uuid,timestamptz,uuid,integer) from public;
grant execute on function public.get_conversation_messages(uuid,timestamptz,uuid,integer) to authenticated;

create or replace function public.get_conversation_inbox()
returns table(conversation_id uuid, kind public.conversation_kind, title text, avatar_object_key text,
    last_message_at timestamptz, latest_body text, other_member_id uuid, other_name text,
    other_username text, unread_count bigint, member_count bigint)
language sql stable security definer set search_path = '' as $$
    select c.id, c.kind, c.title, c.avatar_object_key, c.last_message_at, latest.body,
        other_member.member_id, coalesce(other_profile.full_name, ''), coalesce(other_profile.username, ''),
        (select count(*) from public.messages unread where unread.conversation_id = c.id
            and unread.sender_id <> auth.uid() and unread.deleted_for_everyone_at is null
            and (unread.expires_at is null or unread.expires_at > now())
            and (mine.last_read_at is null or unread.sent_at > mine.last_read_at)),
        (select count(*) from public.conversation_members cm where cm.conversation_id = c.id and cm.left_at is null)
    from public.conversations c
    join public.conversation_members mine on mine.conversation_id = c.id and mine.member_id = auth.uid() and mine.left_at is null
    left join lateral (select cm.member_id from public.conversation_members cm where cm.conversation_id = c.id
        and cm.member_id <> auth.uid() and cm.left_at is null order by cm.joined_at limit 1) other_member on c.kind = 'direct'
    left join public.profiles other_profile on other_profile.id = other_member.member_id
    left join lateral (select case when m.deleted_for_everyone_at is not null then ''
        when m.kind = 'photo' then 'Photo' else m.body end as body from public.messages m
        where m.conversation_id = c.id and (m.expires_at is null or m.expires_at > now())
        order by m.sent_at desc, m.id desc limit 1) latest on true
    where auth.uid() is not null and public.current_member_is_active()
    order by c.last_message_at desc nulls last, c.created_at desc;
$$;
revoke all on function public.get_conversation_inbox() from public;
grant execute on function public.get_conversation_inbox() to authenticated;
