create type public.post_visibility as enum ('public', 'followers');
create type public.comment_policy as enum ('everyone', 'followers', 'disabled');

create table public.posts (
    id uuid primary key default extensions.gen_random_uuid(),
    author_id uuid not null references public.profiles(id) on delete cascade,
    body text not null check (char_length(btrim(body)) between 1 and 2200),
    visibility public.post_visibility not null default 'public',
    comment_policy public.comment_policy not null default 'everyone',
    edited_at timestamptz,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);
create index posts_feed_created_idx on public.posts(created_at desc, id desc);
create index posts_author_created_idx on public.posts(author_id, created_at desc, id desc);

create or replace function public.touch_post_edit()
returns trigger language plpgsql set search_path = '' as $$
begin
    new.updated_at = now();
    new.edited_at = now();
    return new;
end;
$$;
create trigger posts_touch_edit before update on public.posts
for each row execute function public.touch_post_edit();

create table public.post_likes (
    post_id uuid not null references public.posts(id) on delete cascade,
    member_id uuid not null references public.profiles(id) on delete cascade,
    created_at timestamptz not null default now(),
    primary key (post_id, member_id)
);
create index post_likes_member_idx on public.post_likes(member_id, created_at desc);

create table public.post_comments (
    id uuid primary key default extensions.gen_random_uuid(),
    post_id uuid not null references public.posts(id) on delete cascade,
    author_id uuid not null references public.profiles(id) on delete cascade,
    body text not null check (char_length(btrim(body)) between 1 and 1000),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);
create index post_comments_post_created_idx on public.post_comments(post_id, created_at, id);
create or replace function public.touch_comment_edit()
returns trigger language plpgsql set search_path = '' as $$
begin
    new.updated_at = now();
    return new;
end;
$$;
create trigger comments_touch_edit before update on public.post_comments
for each row execute function public.touch_comment_edit();

create table public.post_bookmarks (
    post_id uuid not null references public.posts(id) on delete cascade,
    member_id uuid not null references public.profiles(id) on delete cascade,
    created_at timestamptz not null default now(),
    primary key (post_id, member_id)
);

create table public.post_reposts (
    id uuid primary key default extensions.gen_random_uuid(),
    post_id uuid not null references public.posts(id) on delete cascade,
    member_id uuid not null references public.profiles(id) on delete cascade,
    created_at timestamptz not null default now(),
    unique (post_id, member_id)
);
create index post_reposts_member_created_idx on public.post_reposts(member_id, created_at desc);

create or replace function public.can_view_post(target_post_id uuid)
returns boolean language sql stable security definer
set search_path = ''
as $$
    select exists (
        select 1
        from public.posts p
        join public.profiles owner_profile on owner_profile.id = p.author_id
        where p.id = target_post_id
          and (
            p.author_id = (select auth.uid()) or
            (owner_profile.visibility = 'public' and p.visibility = 'public') or
            exists (select 1 from public.follows f
              where f.follower_id = (select auth.uid()) and f.followed_id = p.author_id and f.state = 'accepted')
          )
    );
$$;
revoke all on function public.can_view_post(uuid) from public;
grant execute on function public.can_view_post(uuid) to authenticated;

create or replace function public.can_comment_on_post(target_post_id uuid)
returns boolean language sql stable security definer
set search_path = ''
as $$
    select exists (
        select 1 from public.posts p
        where p.id = target_post_id and public.can_view_post(p.id)
          and (
            p.author_id = (select auth.uid()) or
            p.comment_policy = 'everyone' or
            (p.comment_policy = 'followers' and exists (select 1 from public.follows f
              where f.follower_id = (select auth.uid()) and f.followed_id = p.author_id and f.state = 'accepted'))
          )
    );
$$;
revoke all on function public.can_comment_on_post(uuid) from public;
grant execute on function public.can_comment_on_post(uuid) to authenticated;

create policy posts_visible on public.posts for select to authenticated
using ((select public.can_view_post(id)));
create policy posts_create_self on public.posts for insert to authenticated
with check (author_id = (select auth.uid()));
create policy posts_edit_self on public.posts for update to authenticated
using (author_id = (select auth.uid())) with check (author_id = (select auth.uid()));
create policy posts_delete_self on public.posts for delete to authenticated
using (author_id = (select auth.uid()));

create policy post_likes_visible on public.post_likes for select to authenticated
using ((select public.can_view_post(post_id)));
create policy post_likes_add_self on public.post_likes for insert to authenticated
with check (member_id = (select auth.uid()) and (select public.can_view_post(post_id)));
create policy post_likes_remove_self on public.post_likes for delete to authenticated
using (member_id = (select auth.uid()));

create policy post_comments_visible on public.post_comments for select to authenticated
using ((select public.can_view_post(post_id)));
create policy post_comments_add_self on public.post_comments for insert to authenticated
with check (author_id = (select auth.uid()) and (select public.can_comment_on_post(post_id)));
create policy post_comments_edit_self on public.post_comments for update to authenticated
using (author_id = (select auth.uid())) with check (author_id = (select auth.uid()));
create policy post_comments_delete_self on public.post_comments for delete to authenticated
using (author_id = (select auth.uid()) or exists (select 1 from public.posts p
  where p.id = post_id and p.author_id = (select auth.uid())));

create policy post_bookmarks_owner on public.post_bookmarks for all to authenticated
using (member_id = (select auth.uid()))
with check (member_id = (select auth.uid()) and (select public.can_view_post(post_id)));

create policy post_reposts_visible on public.post_reposts for select to authenticated
using ((select public.can_view_post(post_id)));
create policy post_reposts_add_self on public.post_reposts for insert to authenticated
with check (member_id = (select auth.uid()) and (select public.can_view_post(post_id)));
create policy post_reposts_remove_self on public.post_reposts for delete to authenticated
using (member_id = (select auth.uid()));

alter table public.posts enable row level security;
alter table public.post_likes enable row level security;
alter table public.post_comments enable row level security;
alter table public.post_bookmarks enable row level security;
alter table public.post_reposts enable row level security;

grant select, insert, update, delete on public.posts, public.post_likes, public.post_comments, public.post_bookmarks, public.post_reposts to authenticated;
revoke insert, update on public.posts from authenticated;
grant insert (author_id, body, visibility, comment_policy) on public.posts to authenticated;
grant update (body, visibility, comment_policy) on public.posts to authenticated;
revoke insert, update on public.post_comments from authenticated;
grant insert (post_id, author_id, body) on public.post_comments to authenticated;
grant update (body) on public.post_comments to authenticated;
revoke insert on public.post_likes, public.post_bookmarks, public.post_reposts from authenticated;
grant insert (post_id, member_id) on public.post_likes, public.post_bookmarks, public.post_reposts to authenticated;
revoke update on public.post_likes, public.post_bookmarks, public.post_reposts from authenticated;

create or replace function public.get_social_feed(before_time timestamptz default null, before_id uuid default null, page_size integer default 25)
returns table (
    post_id uuid,
    author_id uuid,
    body text,
    visibility public.post_visibility,
    comment_policy public.comment_policy,
    created_at timestamptz,
    full_name text,
    username text,
    is_verified boolean,
    like_count bigint,
    comment_count bigint,
    viewer_liked boolean,
    viewer_bookmarked boolean
)
language sql stable security invoker
set search_path = ''
as $$
    select p.id, p.author_id, p.body, p.visibility, p.comment_policy, p.created_at,
           pr.full_name, pr.username, pr.is_verified,
           (select count(*) from public.post_likes l where l.post_id = p.id),
           (select count(*) from public.post_comments c where c.post_id = p.id),
           exists (select 1 from public.post_likes l where l.post_id = p.id and l.member_id = (select auth.uid())),
           exists (select 1 from public.post_bookmarks b where b.post_id = p.id and b.member_id = (select auth.uid()))
    from public.posts p
    join public.profiles pr on pr.id = p.author_id
    where (p.author_id = (select auth.uid()) or exists (select 1 from public.follows f
      where f.follower_id = (select auth.uid()) and f.followed_id = p.author_id and f.state = 'accepted'))
      and (before_time is null or p.created_at < before_time or (p.created_at = before_time and p.id < before_id))
    order by p.created_at desc, p.id desc
    limit greatest(1, least(coalesce(page_size, 25), 50));
$$;
revoke all on function public.get_social_feed(timestamptz, uuid, integer) from public;
grant execute on function public.get_social_feed(timestamptz, uuid, integer) to authenticated;

create or replace function public.get_post_comments(target_post_id uuid, page_size integer default 50)
returns table (
    comment_id uuid,
    author_id uuid,
    body text,
    created_at timestamptz,
    author_name text,
    author_username text
)
language sql stable security invoker
set search_path = ''
as $$
    select c.id, c.author_id, c.body, c.created_at,
           coalesce(pr.full_name, 'EKUSA member'), coalesce(pr.username, '')
    from public.post_comments c
    left join public.profiles pr on pr.id = c.author_id
    where c.post_id = target_post_id
    order by c.created_at asc, c.id asc
    limit greatest(1, least(coalesce(page_size, 50), 100));
$$;
revoke all on function public.get_post_comments(uuid, integer) from public;
grant execute on function public.get_post_comments(uuid, integer) to authenticated;
