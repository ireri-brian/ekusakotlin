-- Search is invoker-rights so profiles RLS continues to decide which rows are visible.
create or replace function public.search_member_directory(search_text text, page_size integer default 40)
returns table (
    id uuid,
    username text,
    full_name text,
    course_department text,
    study_year smallint,
    visibility public.profile_visibility,
    is_verified boolean,
    follow_state text,
    is_self boolean
)
language sql stable security definer
set search_path = ''
as $$
    select p.id, p.username, p.full_name, p.course_department, p.study_year, p.visibility, p.is_verified,
           f.state::text, p.id = (select auth.uid())
    from public.profiles p
    left join public.follows f on f.followed_id = p.id and f.follower_id = (select auth.uid())
    where char_length(btrim(coalesce(search_text, ''))) > 0
      and (select auth.uid()) is not null
      and (
        p.username ilike '%' || btrim(search_text) || '%' or
        p.full_name ilike '%' || btrim(search_text) || '%' or
        p.course_department ilike '%' || btrim(search_text) || '%' or
        p.study_year::text = btrim(search_text)
      )
    order by p.full_name asc, p.username asc
    limit greatest(1, least(coalesce(page_size, 40), 80));
$$;
revoke all on function public.search_member_directory(text, integer) from public;
grant execute on function public.search_member_directory(text, integer) to authenticated;

create or replace function public.get_follow_requests()
returns table (id uuid, username text, full_name text, course_department text, study_year smallint)
language sql stable security definer
set search_path = ''
as $$
    select p.id, p.username, p.full_name, p.course_department, p.study_year
    from public.follows f
    join public.profiles p on p.id = f.follower_id
    where f.followed_id = (select auth.uid()) and f.state = 'pending'
    order by f.created_at asc;
$$;
revoke all on function public.get_follow_requests() from public;
grant execute on function public.get_follow_requests() to authenticated;

create or replace function public.respond_follow_request(requester_id uuid, accept_request boolean)
returns void language plpgsql security definer
set search_path = ''
as $$
begin
    if not exists (select 1 from public.follows f where f.follower_id = requester_id
        and f.followed_id = (select auth.uid()) and f.state = 'pending') then
        raise exception 'Follow request not found';
    end if;
    if accept_request then
        update public.follows set state = 'accepted'
        where follower_id = requester_id and followed_id = (select auth.uid()) and state = 'pending';
    else
        delete from public.follows
        where follower_id = requester_id and followed_id = (select auth.uid()) and state = 'pending';
    end if;
end;
$$;
revoke all on function public.respond_follow_request(uuid, boolean) from public;
grant execute on function public.respond_follow_request(uuid, boolean) to authenticated;
