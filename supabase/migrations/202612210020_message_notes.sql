create table if not exists public.message_notes (
    author_id uuid primary key references public.profiles(id) on delete cascade,
    body text not null check (char_length(btrim(body)) between 1 and 60),
    created_at timestamptz not null default now(),
    expires_at timestamptz not null default (now() + interval '24 hours')
);
alter table public.message_notes enable row level security;
revoke all on public.message_notes from anon, authenticated;
grant select, insert, update, delete on public.message_notes to authenticated;

create or replace function public.get_message_notes()
returns table(author_id uuid, full_name text, username text, body text, expires_at timestamptz)
language sql stable security definer set search_path = '' as $$
    select n.author_id, p.full_name, p.username, n.body, n.expires_at
    from public.message_notes n join public.profiles p on p.id = n.author_id
    where n.expires_at > now()
      and (n.author_id = (select auth.uid()) or exists (
          select 1 from public.conversation_members mine
          join public.conversation_members theirs using (conversation_id)
          join public.conversations c on c.id = mine.conversation_id
          where mine.member_id = (select auth.uid()) and mine.left_at is null
            and theirs.member_id = n.author_id and theirs.left_at is null and c.kind = 'direct'
      ))
    order by (n.author_id = (select auth.uid())) desc, n.created_at desc;
$$;
revoke all on function public.get_message_notes() from public;
grant execute on function public.get_message_notes() to authenticated;

create or replace function public.set_message_note(note_text text)
returns void language plpgsql security definer set search_path = '' as $$
declare me uuid := (select auth.uid()); clean text := btrim(coalesce(note_text, ''));
begin
    if me is null then raise exception 'Sign in to set a note' using errcode = '42501'; end if;
    if char_length(clean) > 60 then raise exception 'Notes are limited to 60 characters'; end if;
    if clean = '' then delete from public.message_notes where author_id = me; return; end if;
    insert into public.message_notes(author_id, body, created_at, expires_at)
    values (me, clean, now(), now() + interval '24 hours')
    on conflict (author_id) do update set body = excluded.body, created_at = now(), expires_at = now() + interval '24 hours';
end;
$$;
revoke all on function public.set_message_note(text) from public;
grant execute on function public.set_message_note(text) to authenticated;
