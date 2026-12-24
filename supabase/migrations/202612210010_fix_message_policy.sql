-- Check reply ownership of the conversation without recursively applying messages RLS.
create or replace function public.is_reply_in_conversation(reply_id uuid, target_conversation uuid)
returns boolean language sql stable security definer set search_path = '' as $$
    select auth.uid() is not null and public.is_conversation_member(target_conversation) and exists (
        select 1 from public.messages m where m.id = reply_id and m.conversation_id = target_conversation
    );
$$;
revoke all on function public.is_reply_in_conversation(uuid, uuid) from public;
grant execute on function public.is_reply_in_conversation(uuid, uuid) to authenticated;

drop policy messages_member_send on public.messages;
create policy messages_member_send on public.messages for insert to authenticated
with check (
    sender_id = (select auth.uid()) and (select public.current_member_is_active())
    and kind = 'text' and (select public.can_send_message(conversation_id))
    and (reply_to is null or public.is_reply_in_conversation(reply_to, conversation_id))
);
