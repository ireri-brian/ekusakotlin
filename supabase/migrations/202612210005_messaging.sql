create type public.conversation_kind as enum ('direct', 'group');
create type public.conversation_member_role as enum ('member', 'admin');
create type public.message_kind as enum ('text', 'photo', 'voice', 'file');

create table public.conversations (
    id uuid primary key default extensions.gen_random_uuid(),
    kind public.conversation_kind not null,
    direct_key text unique,
    created_by uuid not null references public.profiles(id) on delete restrict,
    title text,
    avatar_object_key text,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    last_message_at timestamptz,
    check ((kind = 'direct' and direct_key is not null and title is null) or (kind = 'group' and direct_key is null and title is not null))
);
create index conversations_last_message_idx on public.conversations(last_message_at desc nulls last);

create table public.conversation_members (
    conversation_id uuid not null references public.conversations(id) on delete cascade,
    member_id uuid not null references public.profiles(id) on delete cascade,
    role public.conversation_member_role not null default 'member',
    joined_at timestamptz not null default now(),
    left_at timestamptz,
    last_read_message_id uuid,
    last_read_at timestamptz,
    primary key (conversation_id, member_id)
);
create index conversation_members_member_active_idx on public.conversation_members(member_id, conversation_id) where left_at is null;

create table public.member_blocks (
    blocker_id uuid not null references public.profiles(id) on delete cascade,
    blocked_id uuid not null references public.profiles(id) on delete cascade,
    created_at timestamptz not null default now(),
    primary key (blocker_id, blocked_id),
    check (blocker_id <> blocked_id)
);
create index member_blocks_blocked_idx on public.member_blocks(blocked_id, blocker_id);

create table public.messages (
    id uuid primary key default extensions.gen_random_uuid(),
    conversation_id uuid not null references public.conversations(id) on delete cascade,
    sender_id uuid not null references public.profiles(id) on delete cascade,
    kind public.message_kind not null default 'text',
    body text not null default '' check (char_length(body) <= 6000),
    reply_to uuid references public.messages(id) on delete set null,
    sent_at timestamptz not null default now(),
    edited_at timestamptz,
    deleted_for_everyone_at timestamptz,
    check (kind <> 'text' or char_length(btrim(body)) > 0 or deleted_for_everyone_at is not null),
    check (kind = 'text' or body = '')
);
create index messages_conversation_sent_idx on public.messages(conversation_id, sent_at desc, id desc);
create index messages_sender_sent_idx on public.messages(sender_id, sent_at desc);
create or replace function public.touch_conversation_on_message()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
    update public.conversations set last_message_at = new.sent_at, updated_at = now() where id = new.conversation_id;
    return new;
end;
$$;
create trigger messages_update_conversation_time after insert on public.messages
for each row execute function public.touch_conversation_on_message();

alter table public.conversation_members add constraint conversation_last_read_message_fk
foreign key (last_read_message_id) references public.messages(id) on delete set null;

create table public.message_attachments (
    id uuid primary key default extensions.gen_random_uuid(),
    message_id uuid not null references public.messages(id) on delete cascade,
    object_key text not null unique,
    media_type text not null,
    byte_length bigint not null check (byte_length > 0),
    duration_ms integer,
    created_at timestamptz not null default now()
);

create table public.message_reactions (
    message_id uuid not null references public.messages(id) on delete cascade,
    member_id uuid not null references public.profiles(id) on delete cascade,
    reaction text not null check (reaction in ('like', 'love', 'laugh', 'sad', 'wow')),
    created_at timestamptz not null default now(),
    primary key (message_id, member_id)
);

create or replace function public.is_conversation_member(target_conversation uuid)
returns boolean language sql stable security definer
set search_path = ''
as $$
    select exists (select 1 from public.conversation_members cm
      where cm.conversation_id = target_conversation and cm.member_id = (select auth.uid()) and cm.left_at is null)
$$;
revoke all on function public.is_conversation_member(uuid) from public;
grant execute on function public.is_conversation_member(uuid) to authenticated;

create or replace function public.can_send_message(target_conversation uuid)
returns boolean language sql stable security definer
set search_path = ''
as $$
    select public.is_conversation_member(target_conversation) and exists (
        select 1 from public.conversations c where c.id = target_conversation and
        (c.kind = 'group' or not exists (
            select 1 from public.conversation_members other
            where other.conversation_id = c.id and other.member_id <> (select auth.uid()) and other.left_at is null
              and exists (select 1 from public.member_blocks b where
                (b.blocker_id = other.member_id and b.blocked_id = (select auth.uid())) or
                (b.blocker_id = (select auth.uid()) and b.blocked_id = other.member_id))
        ))
    );
$$;
revoke all on function public.can_send_message(uuid) from public;
grant execute on function public.can_send_message(uuid) to authenticated;

create or replace function public.create_direct_conversation(other_member uuid)
returns uuid language plpgsql security definer
set search_path = ''
as $$
declare me uuid := (select auth.uid()); conv_id uuid; pair_key text;
begin
    if me is null or other_member is null or me = other_member or not exists (select 1 from public.profiles p where p.id = other_member) then
        raise exception 'Invalid conversation member';
    end if;
    if exists (select 1 from public.member_blocks b where (b.blocker_id = me and b.blocked_id = other_member)
        or (b.blocker_id = other_member and b.blocked_id = me)) then
        raise exception 'Direct messaging is unavailable between these accounts' using errcode = '42501';
    end if;
    pair_key := least(me::text, other_member::text) || ':' || greatest(me::text, other_member::text);
    insert into public.conversations(kind, direct_key, created_by)
    values ('direct', pair_key, me)
    on conflict (direct_key) do update set updated_at = public.conversations.updated_at
    returning id into conv_id;
    insert into public.conversation_members(conversation_id, member_id, role)
    values (conv_id, me, 'member'), (conv_id, other_member, 'member')
    on conflict (conversation_id, member_id) do update set left_at = null;
    return conv_id;
end;
$$;
revoke all on function public.create_direct_conversation(uuid) from public;
grant execute on function public.create_direct_conversation(uuid) to authenticated;

create or replace function public.create_group_conversation(group_title text, invitees uuid[])
returns uuid language plpgsql security definer
set search_path = ''
as $$
declare me uuid := (select auth.uid()); conv_id uuid;
begin
    if me is null or char_length(btrim(group_title)) not between 2 and 80 or coalesce(array_length(invitees, 1), 0) > 99 then
        raise exception 'Invalid group details';
    end if;
    if exists (select 1 from unnest(coalesce(invitees, '{}'::uuid[])) requested(id)
        where not exists (select 1 from public.profiles p where p.id = requested.id)) then
        raise exception 'A group member does not exist';
    end if;
    insert into public.conversations(kind, created_by, title) values ('group', me, btrim(group_title)) returning id into conv_id;
    insert into public.conversation_members(conversation_id, member_id, role)
    select conv_id, members.id, case when members.id = me then 'admin'::public.conversation_member_role else 'member'::public.conversation_member_role end
    from (select me as id union select unnest(coalesce(invitees, '{}'::uuid[]))) members
    on conflict do nothing;
    return conv_id;
end;
$$;
revoke all on function public.create_group_conversation(text, uuid[]) from public;
grant execute on function public.create_group_conversation(text, uuid[]) to authenticated;

create or replace function public.get_conversation_inbox()
returns table (
    conversation_id uuid,
    kind public.conversation_kind,
    title text,
    avatar_object_key text,
    last_message_at timestamptz,
    latest_body text,
    other_member_id uuid,
    other_name text,
    other_username text,
    unread_count bigint,
    member_count bigint
)
language sql stable security definer
set search_path = ''
as $$
    select c.id, c.kind, c.title, c.avatar_object_key, c.last_message_at,
           latest.body,
           other_member.member_id,
           coalesce(other_profile.full_name, ''), coalesce(other_profile.username, ''),
           (select count(*) from public.messages unread
             where unread.conversation_id = c.id and unread.sender_id <> (select auth.uid())
               and unread.deleted_for_everyone_at is null and (mine.last_read_at is null or unread.sent_at > mine.last_read_at)),
           (select count(*) from public.conversation_members active_member where active_member.conversation_id = c.id and active_member.left_at is null)
    from public.conversations c
    join public.conversation_members mine on mine.conversation_id = c.id
      and mine.member_id = (select auth.uid()) and mine.left_at is null
    left join lateral (
        select cm.member_id from public.conversation_members cm
        where cm.conversation_id = c.id and cm.member_id <> (select auth.uid()) and cm.left_at is null
        order by cm.joined_at limit 1
    ) other_member on c.kind = 'direct'
    left join public.profiles other_profile on other_profile.id = other_member.member_id
    left join lateral (
        select m.body from public.messages m where m.conversation_id = c.id
        order by m.sent_at desc, m.id desc limit 1
    ) latest on true
    where (select auth.uid()) is not null
    order by c.last_message_at desc nulls last, c.created_at desc;
$$;
revoke all on function public.get_conversation_inbox() from public;
grant execute on function public.get_conversation_inbox() to authenticated;

create or replace function public.get_conversation_messages(target_conversation uuid, before_time timestamptz default null, before_id uuid default null, page_size integer default 80)
returns table (
    id uuid,
    conversation_id uuid,
    sender_id uuid,
    kind public.message_kind,
    body text,
    reply_to uuid,
    sent_at timestamptz,
    edited_at timestamptz,
    deleted_for_everyone_at timestamptz,
    sender_name text,
    sender_username text
)
language sql stable security definer
set search_path = ''
as $$
    select m.id, m.conversation_id, m.sender_id, m.kind,
           case when m.deleted_for_everyone_at is null then m.body else '' end,
           m.reply_to, m.sent_at, m.edited_at, m.deleted_for_everyone_at,
           coalesce(p.full_name, 'EKUSA member'), coalesce(p.username, '')
    from (
        select source.* from public.messages source
        where source.conversation_id = target_conversation
          and (before_time is null or source.sent_at < before_time or (source.sent_at = before_time and source.id < before_id))
        order by source.sent_at desc, source.id desc
        limit greatest(1, least(coalesce(page_size, 80), 100))
    ) m
    join public.profiles p on p.id = m.sender_id
    where (select auth.uid()) is not null and public.is_conversation_member(target_conversation)
    order by m.sent_at asc, m.id asc;
$$;
revoke all on function public.get_conversation_messages(uuid, timestamptz, uuid, integer) from public;
grant execute on function public.get_conversation_messages(uuid, timestamptz, uuid, integer) to authenticated;

create or replace function public.get_conversation_members(target_conversation uuid)
returns table (member_id uuid, full_name text, username text, role public.conversation_member_role, joined_at timestamptz, last_read_message_id uuid)
language sql stable security definer
set search_path = ''
as $$
    select cm.member_id, coalesce(p.full_name, 'EKUSA member'), coalesce(p.username, ''), cm.role, cm.joined_at, cm.last_read_message_id
    from public.conversation_members cm join public.profiles p on p.id = cm.member_id
    where cm.conversation_id = target_conversation and cm.left_at is null
      and (select auth.uid()) is not null and public.is_conversation_member(target_conversation)
    order by cm.role desc, cm.joined_at asc;
$$;
revoke all on function public.get_conversation_members(uuid) from public;
grant execute on function public.get_conversation_members(uuid) to authenticated;

create or replace function public.mark_conversation_read(target_conversation uuid, message_id uuid)
returns void language plpgsql security definer
set search_path = ''
as $$
begin
    if not public.is_conversation_member(target_conversation) or not exists (
        select 1 from public.messages m where m.id = message_id and m.conversation_id = target_conversation
    ) then raise exception 'Message or conversation not found' using errcode = '42501'; end if;
    update public.conversation_members set last_read_message_id = message_id, last_read_at = now()
    where conversation_id = target_conversation and member_id = (select auth.uid()) and left_at is null;
end;
$$;
revoke all on function public.mark_conversation_read(uuid, uuid) from public;
grant execute on function public.mark_conversation_read(uuid, uuid) to authenticated;

create or replace function public.delete_message_for_everyone(target_message uuid)
returns void language plpgsql security definer
set search_path = ''
as $$
begin
    update public.messages set body = '', deleted_for_everyone_at = now()
    where id = target_message and sender_id = (select auth.uid()) and sent_at >= now() - interval '15 minutes'
      and deleted_for_everyone_at is null and public.is_conversation_member(conversation_id);
    if not found then raise exception 'Message cannot be deleted (it may be older than 15 minutes)'; end if;
end;
$$;
revoke all on function public.delete_message_for_everyone(uuid) from public;
grant execute on function public.delete_message_for_everyone(uuid) to authenticated;

create or replace function public.add_group_member(target_conversation uuid, new_member uuid)
returns void language plpgsql security definer
set search_path = ''
as $$
begin
    if not exists (select 1 from public.conversations c join public.conversation_members cm on cm.conversation_id = c.id
      where c.id = target_conversation and c.kind = 'group' and cm.member_id = (select auth.uid())
        and cm.role = 'admin' and cm.left_at is null)
      or not exists (select 1 from public.profiles p where p.id = new_member) then
        raise exception 'Not authorized to manage this group' using errcode = '42501';
    end if;
    insert into public.conversation_members(conversation_id, member_id, role)
    values (target_conversation, new_member, 'member')
    on conflict (conversation_id, member_id) do update set left_at = null, joined_at = now();
end;
$$;
revoke all on function public.add_group_member(uuid, uuid) from public;
grant execute on function public.add_group_member(uuid, uuid) to authenticated;

create or replace function public.remove_group_member(target_conversation uuid, target_member uuid)
returns void language plpgsql security definer
set search_path = ''
as $$
declare actor_role public.conversation_member_role;
begin
    select cm.role into actor_role from public.conversation_members cm
    join public.conversations c on c.id = cm.conversation_id
    where c.id = target_conversation and c.kind = 'group'
      and cm.member_id = (select auth.uid()) and cm.left_at is null;
    if actor_role is null or (target_member <> (select auth.uid()) and actor_role <> 'admin') then
        raise exception 'Not authorized to remove this member' using errcode = '42501';
    end if;
    if target_member = (select auth.uid()) and actor_role = 'admin' and not exists (
        select 1 from public.conversation_members cm where cm.conversation_id = target_conversation
          and cm.role = 'admin' and cm.member_id <> target_member and cm.left_at is null
    ) then raise exception 'Transfer group admin before leaving'; end if;
    update public.conversation_members set left_at = now()
    where conversation_id = target_conversation and member_id = target_member and left_at is null;
end;
$$;
revoke all on function public.remove_group_member(uuid, uuid) from public;
grant execute on function public.remove_group_member(uuid, uuid) to authenticated;

create or replace function public.rename_group(target_conversation uuid, new_title text)
returns void language plpgsql security definer
set search_path = ''
as $$
begin
    if char_length(btrim(new_title)) not between 2 and 80 or not exists (
        select 1 from public.conversations c join public.conversation_members cm on cm.conversation_id = c.id
        where c.id = target_conversation and c.kind = 'group' and cm.member_id = (select auth.uid())
          and cm.role = 'admin' and cm.left_at is null
    ) then raise exception 'Not authorized to rename this group' using errcode = '42501'; end if;
    update public.conversations set title = btrim(new_title), updated_at = now() where id = target_conversation;
end;
$$;
revoke all on function public.rename_group(uuid, text) from public;
grant execute on function public.rename_group(uuid, text) to authenticated;

create or replace function public.block_member(target_member uuid)
returns void language plpgsql security definer
set search_path = ''
as $$
begin
    if target_member = (select auth.uid()) or not exists (select 1 from public.profiles p where p.id = target_member) then
        raise exception 'Invalid member';
    end if;
    insert into public.member_blocks(blocker_id, blocked_id) values ((select auth.uid()), target_member) on conflict do nothing;
end;
$$;
revoke all on function public.block_member(uuid) from public;
grant execute on function public.block_member(uuid) to authenticated;

create or replace function public.unblock_member(target_member uuid)
returns void language sql security definer
set search_path = ''
as $$
    delete from public.member_blocks where blocker_id = (select auth.uid()) and blocked_id = target_member
$$;
revoke all on function public.unblock_member(uuid) from public;
grant execute on function public.unblock_member(uuid) to authenticated;

alter table public.conversations enable row level security;
alter table public.conversation_members enable row level security;
alter table public.member_blocks enable row level security;
alter table public.messages enable row level security;
alter table public.message_attachments enable row level security;
alter table public.message_reactions enable row level security;

create policy conversations_member_read on public.conversations for select to authenticated
using ((select public.is_conversation_member(id)));
create policy conversation_members_visible_to_members on public.conversation_members for select to authenticated
using ((select public.is_conversation_member(conversation_id)));
create policy messages_member_read on public.messages for select to authenticated
using ((select public.is_conversation_member(conversation_id)));
create policy messages_member_send on public.messages for insert to authenticated
with check (
    sender_id = (select auth.uid()) and kind = 'text' and (select public.can_send_message(conversation_id)) and
    (reply_to is null or exists (select 1 from public.messages parent
        where parent.id = messages.reply_to and parent.conversation_id = messages.conversation_id))
);
create policy message_attachments_member_read on public.message_attachments for select to authenticated
using (exists (select 1 from public.messages m where m.id = message_id and public.is_conversation_member(m.conversation_id)));
create policy message_reactions_member_read on public.message_reactions for select to authenticated
using (exists (select 1 from public.messages m where m.id = message_id and public.is_conversation_member(m.conversation_id)));
create policy message_reactions_add_self on public.message_reactions for insert to authenticated
with check (member_id = (select auth.uid()) and exists (select 1 from public.messages m
  where m.id = message_id and m.deleted_for_everyone_at is null and public.is_conversation_member(m.conversation_id)));
create policy message_reactions_remove_self on public.message_reactions for delete to authenticated
using (member_id = (select auth.uid()));
create policy member_blocks_read_self on public.member_blocks for select to authenticated
using (blocker_id = (select auth.uid()));

grant select on public.conversations, public.conversation_members, public.messages, public.message_attachments, public.message_reactions, public.member_blocks to authenticated;
grant insert (conversation_id, sender_id, kind, body, reply_to) on public.messages to authenticated;
grant insert (message_id, member_id, reaction) on public.message_reactions to authenticated;
grant delete on public.message_reactions to authenticated;
-- Conversation membership, read cursors, group management, blocks, and attachment writes use trusted RPCs.

-- Messaging uses unique private topics keyed as conversation:<uuid>:<session-uuid>.
create policy conversation_presence_receive on realtime.messages for select to authenticated
using (extension in ('broadcast', 'presence') and case
    when realtime.topic() ~ '^conversation:[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}:[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$'
    then public.is_conversation_member(split_part(realtime.topic(), ':', 2)::uuid)
    else false end);
create policy conversation_presence_send on realtime.messages for insert to authenticated
with check (extension in ('broadcast', 'presence') and case
    when realtime.topic() ~ '^conversation:[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}:[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$'
    then public.is_conversation_member(split_part(realtime.topic(), ':', 2)::uuid)
    else false end);

do $$
begin
    if not exists (select 1 from pg_publication_tables where pubname = 'supabase_realtime'
        and schemaname = 'public' and tablename = 'messages') then
        execute 'alter publication supabase_realtime add table public.messages';
    end if;
end $$;
