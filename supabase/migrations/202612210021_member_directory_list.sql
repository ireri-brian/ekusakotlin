create or replace function public.search_member_directory(search_text text, page_size integer default 40)
returns table (
    id uuid, username text, full_name text, course_department text, study_year smallint,
    visibility public.profile_visibility, is_verified boolean, follow_state text, is_self boolean
)
language sql stable security definer set search_path = '' as $$
    select p.id, p.username, p.full_name, p.course_department, p.study_year, p.visibility, p.is_verified,
           f.state::text, p.id = (select auth.uid())
    from public.profiles p
    left join public.follows f on f.followed_id = p.id and f.follower_id = (select auth.uid())
    where (select auth.uid()) is not null
      and (char_length(btrim(coalesce(search_text, ''))) = 0
        or p.username ilike '%' || btrim(search_text) || '%'
        or p.full_name ilike '%' || btrim(search_text) || '%'
        or p.course_department ilike '%' || btrim(search_text) || '%'
        or p.study_year::text = btrim(search_text))
    order by p.full_name asc, p.username asc
    limit greatest(1, least(coalesce(page_size, 40), 80));
$$;
revoke all on function public.search_member_directory(text, integer) from public;
grant execute on function public.search_member_directory(text, integer) to authenticated;
