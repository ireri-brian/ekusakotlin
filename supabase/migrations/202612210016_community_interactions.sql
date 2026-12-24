-- Additional photos retain the original image_object_key as the cover.
create table public.post_photos (
    post_id uuid not null references public.posts(id) on delete cascade,
    object_key text not null references public.image_assets(object_key),
    photo_index integer not null check (photo_index between 0 and 9),
    primary key (post_id, photo_index), unique (post_id, object_key)
);
alter table public.post_photos enable row level security;
create policy post_photos_read on public.post_photos for select to authenticated
    using (public.can_view_post(post_id));
revoke all on public.post_photos from anon, authenticated;
grant select on public.post_photos to authenticated;

create function public.create_photo_post(post_body text, post_visibility text, comments_policy text, image_keys text[])
returns uuid language plpgsql security definer set search_path = '' as $$
declare actor uuid := auth.uid(); new_id uuid;
begin
    if actor is null or not public.current_member_is_active()
       or coalesce(cardinality(image_keys), 0) not between 1 and 10
       or (select count(distinct k) from unnest(image_keys) k) <> cardinality(image_keys)
       or exists (select 1 from unnest(image_keys) k where not exists
          (select 1 from public.image_assets a where a.object_key = k and a.owner_id = actor))
    then raise exception 'Photos unavailable'; end if;
    insert into public.posts(author_id, body, visibility, comment_policy, image_object_key)
    values(actor, btrim(post_body), post_visibility::public.post_visibility, comments_policy::public.comment_policy, image_keys[1])
    returning id into new_id;
    insert into public.post_photos(post_id, object_key, photo_index)
    select new_id, k, n::integer - 1 from unnest(image_keys) with ordinality as x(k,n);
    return new_id;
end;
$$;
revoke all on function public.create_photo_post(text,text,text,text[]) from public;
grant execute on function public.create_photo_post(text,text,text,text[]) to authenticated;

create function public.get_post_photos(target_ids uuid[])
returns table(post_id uuid, object_key text, photo_index integer)
language sql stable security definer set search_path = '' as $$
    select x.post_id, x.object_key, x.photo_index from public.post_photos x
    where x.post_id = any(target_ids) and public.can_view_post(x.post_id)
      and exists (select 1 from public.posts p where p.id = x.post_id and p.moderation_state = 'visible')
    order by x.post_id, x.photo_index;
$$;
revoke all on function public.get_post_photos(uuid[]) from public;
grant execute on function public.get_post_photos(uuid[]) to authenticated;

-- Keep the existing media endpoint's authorization path for every carousel image.
create or replace function public.can_read_chat_image(image_key text) returns boolean
language sql stable security definer set search_path = '' as $$
    select (public.can_read_image(image_key) or exists (
        select 1 from public.post_photos x join public.posts p on p.id = x.post_id
        where x.object_key = image_key and p.moderation_state = 'visible' and public.can_view_post(p.id)
    )) and not exists (
        select 1 from public.message_attachments a join public.messages m on m.id = a.message_id
        where a.object_key = image_key and (m.view_once or m.deleted_for_everyone_at is not null
          or (m.expires_at is not null and m.expires_at <= now()))
    );
$$;

alter table public.post_comments add column parent_id uuid references public.post_comments(id) on delete cascade;
create function public.check_comment_parent() returns trigger language plpgsql security definer set search_path = '' as $$
begin
    if new.parent_id is not null and not exists (
        select 1 from public.post_comments c where c.id = new.parent_id and c.post_id = new.post_id and c.parent_id is null
    ) then raise exception 'Reply must belong to a top-level comment on this post'; end if;
    return new;
end;
$$;
revoke all on function public.check_comment_parent() from public;
create trigger check_comment_parent before insert or update of parent_id, post_id on public.post_comments
for each row execute function public.check_comment_parent();
grant insert(parent_id) on public.post_comments to authenticated;
create table public.comment_likes (
    comment_id uuid not null references public.post_comments(id) on delete cascade,
    member_id uuid not null references public.profiles(id) on delete cascade,
    primary key(comment_id, member_id)
);
alter table public.comment_likes enable row level security;
create policy comment_likes_read on public.comment_likes for select to authenticated using (
    exists (select 1 from public.post_comments c where c.id = comment_id and public.can_view_post(c.post_id))
);
create policy comment_likes_add on public.comment_likes for insert to authenticated with check (
    member_id = auth.uid() and exists (select 1 from public.post_comments c
        where c.id = comment_id and public.can_interact_with_post(c.post_id))
);
create policy comment_likes_remove on public.comment_likes for delete to authenticated using (member_id = auth.uid());
grant select, insert, delete on public.comment_likes to authenticated;
create function public.get_threaded_comments(target_post uuid)
returns table(comment_id uuid, author_id uuid, body text, created_at timestamptz,
    author_name text, author_username text, parent_id uuid, like_count bigint, viewer_liked boolean)
language sql stable security invoker set search_path = '' as $$
    select c.id, c.author_id, c.body, c.created_at, coalesce(p.full_name, 'EKUSA member'),
      coalesce(p.username, ''), c.parent_id,
      (select count(*) from public.comment_likes l where l.comment_id = c.id),
      exists (select 1 from public.comment_likes l where l.comment_id = c.id and l.member_id = auth.uid())
    from public.post_comments c left join public.profiles p on p.id = c.author_id
    where c.post_id = target_post and public.can_view_post(target_post)
    order by c.created_at, c.id limit 200;
$$;
revoke all on function public.get_threaded_comments(uuid) from public;
grant execute on function public.get_threaded_comments(uuid) to authenticated;

create table public.saved_collections (
    id uuid primary key default extensions.gen_random_uuid(),
    owner_id uuid not null references public.profiles(id) on delete cascade,
    name text not null check (char_length(btrim(name)) between 1 and 60),
    created_at timestamptz not null default now(),
    unique(owner_id, name)
);
create table public.saved_collection_posts (
    collection_id uuid not null references public.saved_collections(id) on delete cascade,
    post_id uuid not null references public.posts(id) on delete cascade,
    primary key(collection_id, post_id)
);
alter table public.saved_collections enable row level security;
alter table public.saved_collection_posts enable row level security;
create policy collections_own on public.saved_collections for all to authenticated
    using (owner_id = auth.uid()) with check (owner_id = auth.uid() and public.current_member_is_active());
create policy collection_posts_own on public.saved_collection_posts for all to authenticated
    using (exists (select 1 from public.saved_collections c where c.id = collection_id and c.owner_id = auth.uid()))
    with check (public.can_interact_with_post(post_id) and exists
      (select 1 from public.saved_collections c where c.id = collection_id and c.owner_id = auth.uid()));
grant select, insert, update, delete on public.saved_collections, public.saved_collection_posts to authenticated;

create table public.story_views (
    story_id uuid not null references public.image_statuses(id) on delete cascade,
    viewer_id uuid not null references public.profiles(id) on delete cascade,
    viewed_at timestamptz not null default now(),
    primary key(story_id, viewer_id)
);
alter table public.story_views enable row level security;
create policy story_views_read on public.story_views for select to authenticated using (
    viewer_id = auth.uid() or exists (select 1 from public.image_statuses s where s.id = story_id and s.author_id = auth.uid())
);
create policy story_views_add on public.story_views for insert to authenticated with check (
    viewer_id = auth.uid() and exists (select 1 from public.image_statuses s where s.id = story_id
       and s.author_id <> auth.uid() and s.expires_at > now())
);
grant select, insert on public.story_views to authenticated;

-- Invoker security keeps profile and announcement row policies in effect.
create function public.search_community(search_text text)
returns table(kind text, result_id uuid, title text, subtitle text)
language sql stable security invoker set search_path = '' as $$
    with q as (select lower(btrim(search_text)) as s), results as (
      select 'member'::text as kind, p.id, p.full_name as title, p.username::text as subtitle
      from public.search_member_directory(search_text, 80) p, q where length(q.s) >= 2
      union all
      select 'post', p.id, left(p.body, 100), pr.username::text from public.posts p
      join public.profiles pr on pr.id = p.author_id cross join q
      where length(q.s) >= 2 and p.moderation_state = 'visible' and public.can_view_post(p.id)
        and strpos(lower(p.body), q.s) > 0
      union all
      select case when a.event_starts_at is null then 'announcement' else 'event' end,
        a.id, a.title, left(a.body, 100) from public.announcements a cross join q
      where length(q.s) >= 2 and a.published_at is not null and a.removed_at is null
        and (strpos(lower(a.title), q.s) > 0 or strpos(lower(a.body), q.s) > 0)
    ) select r.kind, r.id, r.title, r.subtitle from results r limit 80;
$$;
revoke all on function public.search_community(text) from public;
grant execute on function public.search_community(text) to authenticated;

create function public.record_story_view(target_story uuid) returns void
language plpgsql security definer set search_path = '' as $$
begin
    if auth.uid() is null or not exists (select 1 from public.image_statuses s
        where s.id = target_story and s.author_id <> auth.uid() and s.expires_at > now()
        and exists (select 1 from public.profiles p where p.id = s.author_id and
          (p.visibility = 'public' or exists (select 1 from public.follows f where f.follower_id = auth.uid()
            and f.followed_id = p.id and f.state = 'accepted'))))
    then return; end if;
    insert into public.story_views(story_id, viewer_id) values(target_story, auth.uid()) on conflict do nothing;
end;
$$;
revoke all on function public.record_story_view(uuid) from public;
grant execute on function public.record_story_view(uuid) to authenticated;
create function public.get_story_viewers(target_story uuid)
returns table(viewer_id uuid, full_name text, username text, viewed_at timestamptz)
language sql stable security definer set search_path = '' as $$
    select v.viewer_id, p.full_name, p.username, v.viewed_at from public.story_views v
    join public.profiles p on p.id = v.viewer_id
    where v.story_id = target_story and exists (select 1 from public.image_statuses s
      where s.id = target_story and s.author_id = auth.uid())
    order by v.viewed_at desc;
$$;
revoke all on function public.get_story_viewers(uuid) from public;
grant execute on function public.get_story_viewers(uuid) to authenticated;

create function public.get_collection_posts(target_collection uuid)
returns table(post_id uuid, body text, full_name text)
language sql stable security invoker set search_path = '' as $$
    select p.id, p.body, pr.full_name from public.saved_collection_posts cp
    join public.saved_collections c on c.id = cp.collection_id
    join public.posts p on p.id = cp.post_id join public.profiles pr on pr.id = p.author_id
    where c.id = target_collection and c.owner_id = auth.uid() and public.can_view_post(p.id)
      and p.moderation_state = 'visible';
$$;
revoke all on function public.get_collection_posts(uuid) from public;
grant execute on function public.get_collection_posts(uuid) to authenticated;
