-- Delivery is acknowledged when a signed-in recipient syncs their inbox.
alter table public.conversation_members
    add column last_delivered_message_id uuid references public.messages(id) on delete set null;

create or replace function public.ack_chat_delivery(target_conversation uuid default null)
returns void language plpgsql security definer set search_path = '' as $$
begin
    if auth.uid() is null or not public.current_member_is_active() then return; end if;
    update public.conversation_members cm
    set last_delivered_message_id = latest.id
    from (
        select distinct on (m.conversation_id) m.conversation_id, m.id
        from public.messages m
        join public.conversation_members mine on mine.conversation_id = m.conversation_id
        join public.conversations c on c.id = m.conversation_id and c.kind = 'direct'
        where mine.member_id = auth.uid() and mine.left_at is null and m.sender_id <> auth.uid()
          and (target_conversation is null or m.conversation_id = target_conversation)
          and (m.expires_at is null or m.expires_at > now())
        order by m.conversation_id, m.sent_at desc, m.id desc
    ) latest
    where cm.conversation_id = latest.conversation_id and cm.member_id = auth.uid() and cm.left_at is null
      and not exists (
        select 1 from public.messages old_m join public.messages new_m on new_m.id = latest.id
        where old_m.id = cm.last_delivered_message_id
          and (old_m.sent_at, old_m.id) > (new_m.sent_at, new_m.id)
      );
end;
$$;
revoke all on function public.ack_chat_delivery(uuid) from public;
grant execute on function public.ack_chat_delivery(uuid) to authenticated;

create or replace function public.get_direct_chat_receipts(target_conversation uuid)
returns table(message_id uuid, receipt text)
language sql stable security definer set search_path = '' as $$
    select m.id, case
      when r.id is not null and (m.sent_at, m.id) <= (r.sent_at, r.id) then 'read'
      when d.id is not null and (m.sent_at, m.id) <= (d.sent_at, d.id) then 'delivered'
      else 'sent' end
    from public.messages m
    join public.conversations c on c.id = m.conversation_id and c.kind = 'direct'
    join public.conversation_members other on other.conversation_id = c.id
      and other.member_id <> auth.uid() and other.left_at is null
    left join public.messages r on r.id = other.last_read_message_id and r.conversation_id = c.id
    left join public.messages d on d.id = other.last_delivered_message_id and d.conversation_id = c.id
    where m.conversation_id = target_conversation and m.sender_id = auth.uid()
      and public.is_conversation_member(target_conversation) and public.current_member_is_active()
      and (m.expires_at is null or m.expires_at > now())
    order by m.sent_at desc, m.id desc limit 100;
$$;
revoke all on function public.get_direct_chat_receipts(uuid) from public;
grant execute on function public.get_direct_chat_receipts(uuid) to authenticated;

-- Preserve the newest read marker if concurrent refreshes finish out of order.
create or replace function public.mark_conversation_read(target_conversation uuid, message_id uuid)
returns void language plpgsql security definer set search_path = '' as $$
begin
    if not public.is_conversation_member(target_conversation) or not exists (
        select 1 from public.messages m where m.id = message_id and m.conversation_id = target_conversation
    ) then raise exception 'Message or conversation not found' using errcode = '42501'; end if;
    update public.conversation_members cm set last_read_message_id = message_id,
      last_read_at = (select m.sent_at from public.messages m where m.id = message_id)
    where cm.conversation_id = target_conversation and cm.member_id = auth.uid() and cm.left_at is null
      and not exists (
        select 1 from public.messages old_m join public.messages new_m on new_m.id = message_id
        where old_m.id = cm.last_read_message_id and (old_m.sent_at, old_m.id) > (new_m.sent_at, new_m.id)
      );
end;
$$;
revoke all on function public.mark_conversation_read(uuid,uuid) from public;
grant execute on function public.mark_conversation_read(uuid,uuid) to authenticated;

-- Allow a photo and its caption to be sent in a single message.
do $$
declare constraint_name text;
begin
    for constraint_name in select conname from pg_constraint
      where conrelid = 'public.messages'::regclass and contype = 'c'
        and pg_get_constraintdef(oid) like '%body = %'
    loop
        execute format('alter table public.messages drop constraint %I', constraint_name);
    end loop;
end;
$$;
alter table public.messages add constraint messages_nontext_body
    check (kind in ('text', 'photo') or body = '');

create or replace function public.send_chat_photo(target_conversation uuid, image_key text,
    caption text default '', reply_id uuid default null, lifetime_seconds integer default null,
    open_once boolean default false)
returns uuid language plpgsql security definer set search_path = '' as $$
declare new_id uuid;
begin
    if char_length(coalesce(caption, '')) > 6000 then raise exception 'Caption too long'; end if;
    new_id := public.send_private_message(target_conversation, '', reply_id, lifetime_seconds, image_key, open_once);
    update public.messages set body = btrim(coalesce(caption, '')) where id = new_id;
    return new_id;
end;
$$;
revoke all on function public.send_chat_photo(uuid,text,text,uuid,integer,boolean) from public;
grant execute on function public.send_chat_photo(uuid,text,text,uuid,integer,boolean) to authenticated;
