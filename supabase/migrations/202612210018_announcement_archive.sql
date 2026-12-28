alter table public.announcements add column if not exists archived_at timestamptz;

create index if not exists announcements_archived_idx
    on public.announcements(archived_at, published_at desc)
    where removed_at is null;

drop function if exists public.get_announcements(integer);
create function public.get_announcements(page_size integer default 50)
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
    viewer_has_read boolean,
    archived_at timestamptz
)
language sql stable security invoker set search_path = '' as $$
    select a.id, a.publisher_id, a.category, a.title, a.body, a.event_starts_at, a.event_location,
           a.scheduled_for, a.published_at, a.pinned_at,
           (select count(*) from public.announcement_comments c where c.announcement_id = a.id),
           exists (select 1 from public.announcement_views v where v.announcement_id = a.id and v.member_id = (select auth.uid())),
           a.archived_at
    from public.announcements a
    where a.removed_at is null
      and (a.archived_at is null or (select public.has_permission('announcement.publish')))
      and (a.published_at is not null or a.publisher_id = (select auth.uid())
        or (select public.has_permission('announcement.publish')))
    order by (a.pinned_at is not null) desc, a.pinned_at desc nulls last, a.published_at desc nulls last, a.id desc
    limit greatest(1, least(coalesce(page_size, 50), 100));
$$;
revoke all on function public.get_announcements(integer) from public;
grant execute on function public.get_announcements(integer) to authenticated;

create or replace function public.set_announcement_archived(target_id uuid, should_archive boolean)
returns void language plpgsql security definer set search_path = '' as $$
begin
    if not public.has_permission('announcement.publish') then
        raise exception 'Permission denied' using errcode = '42501';
    end if;
    update public.announcements
       set archived_at = case when should_archive then now() else null end,
           updated_at = now()
     where id = target_id and removed_at is null;
    if not found then raise exception 'Announcement not found'; end if;
end;
$$;
revoke all on function public.set_announcement_archived(uuid, boolean) from public;
grant execute on function public.set_announcement_archived(uuid, boolean) to authenticated;
