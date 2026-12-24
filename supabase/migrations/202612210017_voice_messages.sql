create table public.voice_assets (
    object_key text primary key,
    owner_id uuid not null references public.profiles(id) on delete cascade,
    conversation_id uuid not null references public.conversations(id) on delete cascade,
    byte_length integer not null check (byte_length between 1 and 2097152),
    created_at timestamptz not null default now()
);
alter table public.voice_assets enable row level security;
revoke all on public.voice_assets from anon, authenticated;
grant all on public.voice_assets to service_role;

create function public.send_voice_message(target_conversation uuid, audio_key text, reply_id uuid default null, lifetime_seconds integer default null)
returns uuid language plpgsql security definer set search_path = '' as $$
declare actor uuid := auth.uid(); new_id uuid; asset public.voice_assets%rowtype;
begin
    if actor is null or not public.current_member_is_active() or not public.can_send_message(target_conversation)
       or (lifetime_seconds is not null and lifetime_seconds not in (86400,604800,7776000))
       or (reply_id is not null and not public.is_reply_in_conversation(reply_id, target_conversation))
    then raise exception 'Message unavailable'; end if;
    select * into asset from public.voice_assets a where a.object_key = audio_key
      and a.owner_id = actor and a.conversation_id = target_conversation;
    if not found then raise exception 'Audio unavailable'; end if;
    insert into public.messages(conversation_id, sender_id, kind, body, reply_to, expires_at)
    values(target_conversation, actor, 'voice', '', reply_id,
      case when lifetime_seconds is null then null else now() + make_interval(secs => lifetime_seconds) end)
    returning id into new_id;
    insert into public.message_attachments(message_id, object_key, media_type, byte_length)
    values(new_id, audio_key, 'audio/mp4', asset.byte_length);
    return new_id;
end;
$$;
revoke all on function public.send_voice_message(uuid,text,uuid,integer) from public;
grant execute on function public.send_voice_message(uuid,text,uuid,integer) to authenticated;

create function public.can_read_voice(message_key text) returns boolean
language sql stable security definer set search_path = '' as $$
    select auth.uid() is not null and exists (
      select 1 from public.message_attachments a join public.messages m on m.id = a.message_id
      where a.object_key = message_key and m.kind = 'voice' and m.deleted_for_everyone_at is null
        and (m.expires_at is null or m.expires_at > now()) and public.is_conversation_member(m.conversation_id)
    );
$$;
revoke all on function public.can_read_voice(text) from public;
grant execute on function public.can_read_voice(text) to authenticated;
create function public.get_voice_links(target_ids uuid[])
returns table(target_id uuid, object_key text) language sql stable security definer set search_path = '' as $$
    select a.message_id, a.object_key from public.message_attachments a
    where a.message_id = any(target_ids) and public.can_read_voice(a.object_key);
$$;
revoke all on function public.get_voice_links(uuid[]) from public;
grant execute on function public.get_voice_links(uuid[]) to authenticated;

create function public.get_message_reactions(target_ids uuid[])
returns table(message_id uuid, member_id uuid, reaction text)
language sql stable security definer set search_path = '' as $$
    select r.message_id, r.member_id, r.reaction from public.message_reactions r
    join public.messages m on m.id = r.message_id where r.message_id = any(target_ids)
      and public.is_conversation_member(m.conversation_id) and m.deleted_for_everyone_at is null
      and (m.expires_at is null or m.expires_at > now());
$$;
revoke all on function public.get_message_reactions(uuid[]) from public;
grant execute on function public.get_message_reactions(uuid[]) to authenticated;
