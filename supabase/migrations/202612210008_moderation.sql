create type public.post_moderation_state as enum ('visible', 'hidden', 'removed');
create type public.report_state as enum ('open', 'reviewed', 'dismissed');
create type public.appeal_state as enum ('open', 'approved', 'denied');

alter table public.posts add column moderation_state public.post_moderation_state not null default 'visible';
alter table public.posts add column moderated_at timestamptz;
alter table public.posts add column moderated_by uuid references public.profiles(id) on delete set null;
alter table public.posts add column moderation_note text;
create index posts_moderation_feed_idx on public.posts(moderation_state, created_at desc, id desc);

create table public.moderation_settings (
    singleton boolean primary key default true check (singleton),
    report_threshold smallint not null default 5 check (report_threshold between 2 and 20),
    updated_at timestamptz not null default now(),
    updated_by uuid references public.profiles(id) on delete set null
);
insert into public.moderation_settings(singleton, report_threshold) values (true, 5);
alter table public.moderation_settings enable row level security;

create table public.content_reports (
    id uuid primary key default extensions.gen_random_uuid(),
    post_id uuid not null,
    post_author_id uuid references public.profiles(id) on delete set null,
    post_snapshot text not null check (char_length(post_snapshot) <= 2200),
    reporter_id uuid not null references public.profiles(id) on delete cascade,
    reason_code text not null check (reason_code in ('spam', 'harassment', 'hate', 'nudity', 'violence', 'misinformation', 'other')),
    explanation text not null default '' check (char_length(explanation) <= 1000),
    state public.report_state not null default 'open',
    created_at timestamptz not null default now(),
    reviewed_at timestamptz,
    reviewed_by uuid references public.profiles(id) on delete set null,
    review_note text,
    unique (post_id, reporter_id),
    check (review_note is null or char_length(review_note) <= 1000)
);
create index content_reports_queue_idx on public.content_reports(state, created_at desc);
create index content_reports_post_state_idx on public.content_reports(post_id, state, created_at desc);

create table public.moderation_events (
    id uuid primary key default extensions.gen_random_uuid(),
    post_id uuid,
    member_id uuid references public.profiles(id) on delete set null,
    suspension_id uuid references public.account_suspensions(id) on delete set null,
    actor_id uuid references public.profiles(id) on delete set null,
    action text not null,
    triggering_report_ids uuid[] not null default '{}'::uuid[],
    details jsonb not null default '{}'::jsonb,
    created_at timestamptz not null default now()
);
create index moderation_events_post_idx on public.moderation_events(post_id, created_at desc);

create table public.moderation_appeals (
    id uuid primary key default extensions.gen_random_uuid(),
    member_id uuid not null references public.profiles(id) on delete cascade,
    post_id uuid,
    suspension_id uuid references public.account_suspensions(id) on delete cascade,
    reason text not null check (char_length(btrim(reason)) between 10 and 1000),
    state public.appeal_state not null default 'open',
    submitted_at timestamptz not null default now(),
    reviewed_at timestamptz,
    reviewed_by uuid references public.profiles(id) on delete set null,
    resolution_note text,
    check ((post_id is null) <> (suspension_id is null)),
    check (resolution_note is null or char_length(resolution_note) <= 1000)
);
create unique index moderation_appeals_open_post_idx on public.moderation_appeals(member_id, post_id)
where state = 'open' and post_id is not null;
create unique index moderation_appeals_open_suspension_idx on public.moderation_appeals(member_id, suspension_id)
where state = 'open' and suspension_id is not null;
create index moderation_appeals_queue_idx on public.moderation_appeals(state, submitted_at desc);

alter table public.content_reports enable row level security;
alter table public.moderation_events enable row level security;
alter table public.moderation_appeals enable row level security;
create policy reports_reporter_or_reviewer_read on public.content_reports for select to authenticated
using (reporter_id = (select auth.uid()) or (select public.has_permission('reports.review')));
create policy moderation_events_owner_or_reviewer_read on public.moderation_events for select to authenticated
using ((select public.has_permission('reports.review')) or exists (
    select 1 from public.posts p where p.id = moderation_events.post_id and p.author_id = (select auth.uid())
));
create policy moderation_appeals_owner_or_reviewer_read on public.moderation_appeals for select to authenticated
using (member_id = (select auth.uid()) or (select public.has_permission('reports.review')));
revoke all on public.content_reports, public.moderation_events, public.moderation_appeals, public.moderation_settings from public, anon, authenticated;
grant select on public.content_reports, public.moderation_events, public.moderation_appeals to authenticated;
-- Report, moderation, appeal, and settings mutations are RPC-only.

revoke update on public.posts from authenticated;
grant update (body, visibility, comment_policy) on public.posts to authenticated;
drop policy posts_edit_self on public.posts;
create policy posts_edit_self on public.posts for update to authenticated
using (author_id = (select auth.uid()) and (select public.current_member_is_active()) and moderation_state = 'visible')
with check (author_id = (select auth.uid()) and (select public.current_member_is_active()) and moderation_state = 'visible');

create or replace function public.can_view_post(target_post_id uuid)
returns boolean language sql stable security definer set search_path = '' as $$
    select exists (
        select 1 from public.posts p join public.profiles owner_profile on owner_profile.id = p.author_id
        where p.id = target_post_id and (
            p.author_id = (select auth.uid()) or public.has_permission('reports.review') or
            ((p.moderation_state = 'visible') and (
                (owner_profile.visibility = 'public' and p.visibility = 'public') or
                exists (select 1 from public.follows f where f.follower_id = (select auth.uid())
                    and f.followed_id = p.author_id and f.state = 'accepted')
            ))
        )
    )
$$;
revoke all on function public.can_view_post(uuid) from public;
grant execute on function public.can_view_post(uuid) to authenticated;

create or replace function public.can_comment_on_post(target_post_id uuid)
returns boolean language sql stable security definer set search_path = '' as $$
    select public.current_member_is_active() and exists (select 1 from public.posts p
        where p.id = target_post_id and p.moderation_state = 'visible' and public.can_view_post(p.id)
          and (p.author_id = (select auth.uid()) or p.comment_policy = 'everyone'
            or (p.comment_policy = 'followers' and exists (select 1 from public.follows f
                where f.follower_id = (select auth.uid()) and f.followed_id = p.author_id and f.state = 'accepted'))))
$$;
revoke all on function public.can_comment_on_post(uuid) from public;
grant execute on function public.can_comment_on_post(uuid) to authenticated;

create or replace function public.can_interact_with_post(target_post_id uuid)
returns boolean language sql stable security definer set search_path = '' as $$
    select public.current_member_is_active() and exists (select 1 from public.posts p
        where p.id = target_post_id and p.moderation_state = 'visible' and public.can_view_post(p.id))
$$;
revoke all on function public.can_interact_with_post(uuid) from public;
grant execute on function public.can_interact_with_post(uuid) to authenticated;

drop policy post_likes_add_self on public.post_likes;
create policy post_likes_add_self on public.post_likes for insert to authenticated
with check (member_id = (select auth.uid()) and (select public.can_interact_with_post(post_id)));
drop policy post_bookmarks_owner on public.post_bookmarks;
create policy post_bookmarks_owner on public.post_bookmarks for all to authenticated
using (member_id = (select auth.uid()))
with check (member_id = (select auth.uid()) and (select public.can_interact_with_post(post_id)));
drop policy post_reposts_add_self on public.post_reposts;
create policy post_reposts_add_self on public.post_reposts for insert to authenticated
with check (member_id = (select auth.uid()) and (select public.can_interact_with_post(post_id)));
drop policy post_comments_edit_self on public.post_comments;
create policy post_comments_edit_self on public.post_comments for update to authenticated
using (author_id = (select auth.uid()) and (select public.can_comment_on_post(post_id)))
with check (author_id = (select auth.uid()) and (select public.can_comment_on_post(post_id)));

drop function public.get_social_feed(timestamptz, uuid, integer);
create function public.get_social_feed(before_time timestamptz default null, before_id uuid default null, page_size integer default 25)
returns table (
    post_id uuid, author_id uuid, body text, visibility public.post_visibility, comment_policy public.comment_policy,
    created_at timestamptz, full_name text, username text, is_verified boolean, like_count bigint,
    comment_count bigint, viewer_liked boolean, viewer_bookmarked boolean, moderation_state public.post_moderation_state
)
language sql stable security invoker set search_path = '' as $$
    select p.id, p.author_id, p.body, p.visibility, p.comment_policy, p.created_at,
        pr.full_name, pr.username, pr.is_verified,
        (select count(*) from public.post_likes l where l.post_id = p.id),
        (select count(*) from public.post_comments c where c.post_id = p.id),
        exists (select 1 from public.post_likes l where l.post_id = p.id and l.member_id = (select auth.uid())),
        exists (select 1 from public.post_bookmarks b where b.post_id = p.id and b.member_id = (select auth.uid())),
        p.moderation_state
    from public.posts p join public.profiles pr on pr.id = p.author_id
    where (p.author_id = (select auth.uid()) or exists (select 1 from public.follows f
        where f.follower_id = (select auth.uid()) and f.followed_id = p.author_id and f.state = 'accepted'))
      and (before_time is null or p.created_at < before_time or (p.created_at = before_time and p.id < before_id))
    order by p.created_at desc, p.id desc limit greatest(1, least(coalesce(page_size, 25), 50));
$$;
revoke all on function public.get_social_feed(timestamptz, uuid, integer) from public;
grant execute on function public.get_social_feed(timestamptz, uuid, integer) to authenticated;

create or replace function public.submit_post_report(target_post uuid, reason_code text, explanation_text text default '')
returns table (report_id uuid, post_was_hidden boolean)
language plpgsql security definer set search_path = '' as $$
declare actor uuid := (select auth.uid()); target_author uuid; target_body text; current_state public.post_moderation_state;
        threshold integer; open_count integer; new_report uuid; was_hidden boolean := false; trigger_ids uuid[];
begin
    if actor is null then raise exception 'Sign in to report content' using errcode = '42501'; end if;
    if reason_code not in ('spam', 'harassment', 'hate', 'nudity', 'violence', 'misinformation', 'other')
       or char_length(coalesce(explanation_text, '')) > 1000 then raise exception 'Invalid report details'; end if;
    select p.author_id, p.body, p.moderation_state into target_author, target_body, current_state
    from public.posts p where p.id = target_post and public.can_view_post(p.id) for update;
    if target_author is null or target_author = actor or current_state <> 'visible' then
        raise exception 'This post cannot be reported';
    end if;
    insert into public.content_reports(post_id, post_author_id, post_snapshot, reporter_id, reason_code, explanation)
    values (target_post, target_author, target_body, actor, reason_code, btrim(coalesce(explanation_text, '')))
    on conflict (post_id, reporter_id) do nothing returning id into new_report;
    if new_report is null then raise exception 'You have already reported this post'; end if;
    insert into public.moderation_events(post_id, member_id, actor_id, action, triggering_report_ids, details)
    values (target_post, target_author, actor, 'post.report_submitted', array[new_report], jsonb_build_object('reason_code', reason_code));
    select s.report_threshold into threshold from public.moderation_settings s where s.singleton;
    select count(*) into open_count from public.content_reports r where r.post_id = target_post and r.state = 'open';
    if open_count >= threshold then
        select array_agg(recent.id order by recent.created_at, recent.id) into trigger_ids from (
            select r.id, r.created_at from public.content_reports r
            where r.post_id = target_post and r.state = 'open' order by r.created_at desc, r.id desc limit threshold
        ) recent;
        update public.posts set moderation_state = 'hidden', moderated_at = now(), moderated_by = null,
            moderation_note = 'Hidden automatically after independent member reports'
        where id = target_post and moderation_state = 'visible';
        was_hidden := found;
        if was_hidden then
            insert into public.moderation_events(post_id, action, triggering_report_ids, details)
            values (target_post, 'post.auto_hidden', coalesce(trigger_ids, '{}'::uuid[]), jsonb_build_object('threshold', threshold));
            insert into public.admin_audit_logs(action, resource_type, resource_id, details)
            values ('post.auto_hidden', 'post', target_post, jsonb_build_object('threshold', threshold, 'report_ids', trigger_ids));
        end if;
    end if;
    return query select new_report, was_hidden;
end;
$$;
revoke all on function public.submit_post_report(uuid, text, text) from public;
grant execute on function public.submit_post_report(uuid, text, text) to authenticated;

create or replace function public.close_moderation_records_on_post_delete()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
    update public.content_reports r set state = 'dismissed', reviewed_at = now(),
        review_note = 'Post was deleted by its author'
    where r.post_id = old.id and r.state = 'open';
    update public.moderation_appeals a set state = 'denied', reviewed_at = now(),
        resolution_note = 'Post was deleted while the appeal was open'
    where a.post_id = old.id and a.state = 'open';
    insert into public.moderation_events(post_id, member_id, actor_id, action, details)
    values (old.id, old.author_id, old.author_id, 'post.deleted', '{}'::jsonb);
    return old;
end;
$$;
create trigger post_delete_close_moderation before delete on public.posts
for each row execute function public.close_moderation_records_on_post_delete();

create or replace function public.get_moderation_report_threshold()
returns integer language plpgsql stable security definer set search_path = '' as $$
begin
    if not public.has_permission('reports.review') then
        raise exception 'Not authorized to view moderation settings' using errcode = '42501';
    end if;
    return (select s.report_threshold::integer from public.moderation_settings s where s.singleton);
end;
$$;
revoke all on function public.get_moderation_report_threshold() from public;
grant execute on function public.get_moderation_report_threshold() to authenticated;

create or replace function public.set_moderation_report_threshold(new_threshold integer)
returns void language plpgsql security definer set search_path = '' as $$
declare actor uuid := (select auth.uid());
begin
    if actor is null or not public.has_permission('reports.review') then
        raise exception 'Not authorized to change moderation settings' using errcode = '42501';
    end if;
    if new_threshold is null or new_threshold not between 2 and 20 then
        raise exception 'Report threshold must be between 2 and 20';
    end if;
    update public.moderation_settings set report_threshold = new_threshold, updated_at = now(), updated_by = actor where singleton;
    insert into public.admin_audit_logs(actor_id, action, resource_type, details)
    values (actor, 'moderation.threshold_changed', 'moderation_settings', jsonb_build_object('report_threshold', new_threshold));
end;
$$;
revoke all on function public.set_moderation_report_threshold(integer) from public;
grant execute on function public.set_moderation_report_threshold(integer) to authenticated;

create or replace function public.admin_get_report_queue(page_size integer default 100)
returns table (
    report_id uuid, post_id uuid, reporter_name text, reporter_username text, reason_code text,
    explanation text, report_created_at timestamptz, post_author_id uuid, post_author_name text,
    post_body text, moderation_state public.post_moderation_state, open_report_count bigint
)
language plpgsql stable security definer set search_path = '' as $$
begin
    if not public.has_permission('reports.review') then
        raise exception 'Not authorized to review reports' using errcode = '42501';
    end if;
    return query select r.id, r.post_id, coalesce(reporter.full_name, 'Former member'),
        coalesce(reporter.username, ''), r.reason_code, r.explanation, r.created_at, r.post_author_id,
        coalesce(author.full_name, 'Former member'), coalesce(p.body, r.post_snapshot),
        coalesce(p.moderation_state, 'removed'::public.post_moderation_state),
        (select count(*) from public.content_reports open_report where open_report.post_id = r.post_id and open_report.state = 'open')
    from public.content_reports r
    left join public.profiles reporter on reporter.id = r.reporter_id
    left join public.profiles author on author.id = r.post_author_id
    left join public.posts p on p.id = r.post_id
    where r.state = 'open'
    order by r.created_at asc, r.id asc limit greatest(1, least(coalesce(page_size, 100), 200));
end;
$$;
revoke all on function public.admin_get_report_queue(integer) from public;
grant execute on function public.admin_get_report_queue(integer) to authenticated;

create or replace function public.admin_review_post(target_post uuid, decision_code text, review_note_text text default '')
returns void language plpgsql security definer set search_path = '' as $$
declare actor uuid := (select auth.uid()); next_state public.post_moderation_state; old_state public.post_moderation_state;
begin
    if actor is null or not public.has_permission('reports.review') then
        raise exception 'Not authorized to moderate posts' using errcode = '42501';
    end if;
    if decision_code is null or decision_code not in ('restore', 'remove', 'keep_hidden') or char_length(coalesce(review_note_text, '')) > 1000 then
        raise exception 'Invalid moderation decision';
    end if;
    next_state := case decision_code when 'restore' then 'visible'::public.post_moderation_state
        when 'remove' then 'removed'::public.post_moderation_state else 'hidden'::public.post_moderation_state end;
    select p.moderation_state into old_state from public.posts p where p.id = target_post for update;
    if old_state is null then raise exception 'Post not found'; end if;
    update public.posts set moderation_state = next_state, moderated_at = now(), moderated_by = actor,
        moderation_note = nullif(btrim(coalesce(review_note_text, '')), '') where id = target_post;
    update public.content_reports set state = 'reviewed', reviewed_at = now(), reviewed_by = actor,
        review_note = nullif(btrim(coalesce(review_note_text, '')), '')
    where post_id = target_post and state = 'open';
    insert into public.moderation_events(post_id, actor_id, action, details)
    values (target_post, actor, 'post.' || decision_code,
        jsonb_build_object('previous_state', old_state, 'new_state', next_state, 'note', btrim(coalesce(review_note_text, ''))));
    insert into public.admin_audit_logs(actor_id, action, resource_type, resource_id, details)
    values (actor, 'post.moderated.' || decision_code, 'post', target_post,
        jsonb_build_object('previous_state', old_state, 'new_state', next_state, 'note', btrim(coalesce(review_note_text, ''))));
end;
$$;
revoke all on function public.admin_review_post(uuid, text, text) from public;
grant execute on function public.admin_review_post(uuid, text, text) to authenticated;

create or replace function public.submit_post_appeal(target_post uuid, reason_text text)
returns uuid language plpgsql security definer set search_path = '' as $$
declare actor uuid := (select auth.uid()); appeal_id uuid;
begin
    if actor is null then raise exception 'Sign in to appeal a moderation action' using errcode = '42501'; end if;
    if char_length(btrim(coalesce(reason_text, ''))) not between 10 and 1000 then
        raise exception 'Appeal reason must be between 10 and 1,000 characters';
    end if;
    if not exists (select 1 from public.posts p where p.id = target_post and p.author_id = actor
        and p.moderation_state in ('hidden', 'removed')) then
        raise exception 'This post is not eligible for appeal';
    end if;
    insert into public.moderation_appeals(member_id, post_id, reason)
    values (actor, target_post, btrim(reason_text)) returning id into appeal_id;
    insert into public.moderation_events(post_id, member_id, actor_id, action, details)
    values (target_post, actor, actor, 'post.appeal_submitted', jsonb_build_object('appeal_id', appeal_id));
    return appeal_id;
end;
$$;
revoke all on function public.submit_post_appeal(uuid, text) from public;
grant execute on function public.submit_post_appeal(uuid, text) to authenticated;

create or replace function public.get_my_active_suspension()
returns table (suspension_id uuid, reason text, ends_at timestamptz)
language sql stable security definer set search_path = '' as $$
    select s.id, s.reason, s.ends_at from public.account_suspensions s
    where s.member_id = (select auth.uid()) and s.lifted_at is null and s.starts_at <= now() and s.ends_at > now()
    order by s.starts_at desc limit 1
$$;
revoke all on function public.get_my_active_suspension() from public;
grant execute on function public.get_my_active_suspension() to authenticated;

create or replace function public.submit_suspension_appeal(target_suspension uuid, reason_text text)
returns uuid language plpgsql security definer set search_path = '' as $$
declare actor uuid := (select auth.uid()); appeal_id uuid;
begin
    if actor is null then raise exception 'Sign in to appeal a suspension' using errcode = '42501'; end if;
    if char_length(btrim(coalesce(reason_text, ''))) not between 10 and 1000 then
        raise exception 'Appeal reason must be between 10 and 1,000 characters';
    end if;
    if not exists (select 1 from public.account_suspensions s where s.id = target_suspension and s.member_id = actor
        and s.lifted_at is null and s.starts_at <= now() and s.ends_at > now()) then
        raise exception 'This suspension is not eligible for appeal';
    end if;
    insert into public.moderation_appeals(member_id, suspension_id, reason)
    values (actor, target_suspension, btrim(reason_text)) returning id into appeal_id;
    insert into public.moderation_events(member_id, suspension_id, actor_id, action, details)
    values (actor, target_suspension, actor, 'suspension.appeal_submitted', jsonb_build_object('appeal_id', appeal_id));
    return appeal_id;
end;
$$;
revoke all on function public.submit_suspension_appeal(uuid, text) from public;
grant execute on function public.submit_suspension_appeal(uuid, text) to authenticated;

create or replace function public.get_my_moderation_appeals(page_size integer default 50)
returns table (
    appeal_id uuid, post_id uuid, suspension_id uuid, reason text, state public.appeal_state,
    submitted_at timestamptz, resolution_note text
)
language sql stable security definer set search_path = '' as $$
    select a.id, a.post_id, a.suspension_id, a.reason, a.state, a.submitted_at, a.resolution_note
    from public.moderation_appeals a where a.member_id = (select auth.uid())
    order by a.submitted_at desc limit greatest(1, least(coalesce(page_size, 50), 100))
$$;
revoke all on function public.get_my_moderation_appeals(integer) from public;
grant execute on function public.get_my_moderation_appeals(integer) to authenticated;

create or replace function public.admin_get_appeal_queue(page_size integer default 100)
returns table (
    appeal_id uuid, member_id uuid, member_name text, member_username text, post_id uuid,
    suspension_id uuid, reason text, submitted_at timestamptz, post_body text, current_post_state public.post_moderation_state,
    suspension_reason text
)
language plpgsql stable security definer set search_path = '' as $$
begin
    if not public.has_permission('reports.review') then
        raise exception 'Not authorized to review appeals' using errcode = '42501';
    end if;
    return query select a.id, a.member_id, coalesce(pr.full_name, 'Former member'), coalesce(pr.username, ''),
        a.post_id, a.suspension_id, a.reason, a.submitted_at, p.body,
        p.moderation_state, s.reason
    from public.moderation_appeals a
    left join public.profiles pr on pr.id = a.member_id
    left join public.posts p on p.id = a.post_id
    left join public.account_suspensions s on s.id = a.suspension_id
    where a.state = 'open' order by a.submitted_at asc, a.id asc
    limit greatest(1, least(coalesce(page_size, 100), 200));
end;
$$;
revoke all on function public.admin_get_appeal_queue(integer) from public;
grant execute on function public.admin_get_appeal_queue(integer) to authenticated;

create or replace function public.admin_review_appeal(target_appeal uuid, should_approve boolean, resolution_note_text text default '')
returns void language plpgsql security definer set search_path = '' as $$
declare actor uuid := (select auth.uid()); appeal_row public.moderation_appeals%rowtype; target_author uuid;
begin
    if actor is null or not public.has_permission('reports.review') then
        raise exception 'Not authorized to review appeals' using errcode = '42501';
    end if;
    if should_approve is null then raise exception 'Choose whether to approve or deny the appeal'; end if;
    if char_length(coalesce(resolution_note_text, '')) > 1000 then raise exception 'Resolution note is too long'; end if;
    select * into appeal_row from public.moderation_appeals a where a.id = target_appeal and a.state = 'open' for update;
    if not found then raise exception 'Open appeal not found'; end if;
    if should_approve and appeal_row.post_id is not null then
        select p.author_id into target_author from public.posts p where p.id = appeal_row.post_id for update;
        if target_author is null then raise exception 'The appealed post no longer exists'; end if;
        update public.posts set moderation_state = 'visible', moderated_at = now(), moderated_by = actor,
            moderation_note = nullif(btrim(coalesce(resolution_note_text, '')), '') where id = appeal_row.post_id;
    elsif should_approve and appeal_row.suspension_id is not null then
        if exists (select 1 from public.account_suspensions s join public.member_roles mr on mr.member_id = s.member_id
            join public.roles r on r.id = mr.role_id where s.id = appeal_row.suspension_id and r.code = 'super_admin')
            and not public.current_user_is_super_admin() then
            raise exception 'Only a Super Administrator can approve a suspension appeal for a Super Administrator' using errcode = '42501';
        end if;
        update public.account_suspensions set lifted_at = now(), lifted_by = actor where id = appeal_row.suspension_id and lifted_at is null;
    end if;
    update public.moderation_appeals set state = case when should_approve then 'approved'::public.appeal_state else 'denied'::public.appeal_state end,
        reviewed_at = now(), reviewed_by = actor, resolution_note = nullif(btrim(coalesce(resolution_note_text, '')), '') where id = target_appeal;
    insert into public.moderation_events(post_id, member_id, suspension_id, actor_id, action, details)
    values (appeal_row.post_id, appeal_row.member_id, appeal_row.suspension_id, actor,
        case when should_approve then 'appeal.approved' else 'appeal.denied' end,
        jsonb_build_object('appeal_id', target_appeal, 'resolution_note', btrim(coalesce(resolution_note_text, ''))));
    insert into public.admin_audit_logs(actor_id, action, resource_type, resource_id, details)
    values (actor, case when should_approve then 'appeal.approved' else 'appeal.denied' end, 'moderation_appeal', target_appeal,
        jsonb_build_object('member_id', appeal_row.member_id, 'post_id', appeal_row.post_id,
            'suspension_id', appeal_row.suspension_id, 'resolution_note', btrim(coalesce(resolution_note_text, ''))));
end;
$$;
revoke all on function public.admin_review_appeal(uuid, boolean, text) from public;
grant execute on function public.admin_review_appeal(uuid, boolean, text) to authenticated;

create or replace function public.get_my_blocked_members()
returns table (blocked_member_id uuid, full_name text, username text)
language sql stable security definer set search_path = '' as $$
    select p.id, p.full_name, p.username from public.member_blocks b
    join public.profiles p on p.id = b.blocked_id where b.blocker_id = (select auth.uid())
    order by p.full_name, p.username
$$;
revoke all on function public.get_my_blocked_members() from public;
grant execute on function public.get_my_blocked_members() to authenticated;

drop function public.get_my_admin_capabilities();
create function public.get_my_admin_capabilities()
returns table (
    can_manage_members boolean, can_suspend_members boolean, can_verify_accounts boolean,
    can_manage_roles boolean, can_read_audit boolean, can_review_reports boolean, is_super_admin boolean,
    is_suspended boolean, suspension_reason text, suspension_ends_at timestamptz
)
language sql stable security definer set search_path = '' as $$
    select public.has_permission('members.manage'), public.has_permission('members.suspend'),
        public.current_user_is_super_admin() and public.has_permission('accounts.verify'),
        public.current_user_is_super_admin() and public.has_permission('roles.manage'),
        public.has_permission('audit.read'), public.has_permission('reports.review'), public.current_user_is_super_admin(),
        s.id is not null, s.reason, s.ends_at
    from (select 1) singleton
    left join lateral (select x.id, x.reason, x.ends_at from public.account_suspensions x
        where x.member_id = (select auth.uid()) and x.lifted_at is null and x.starts_at <= now() and x.ends_at > now()
        order by x.starts_at desc limit 1) s on true
    where (select auth.uid()) is not null
$$;
revoke all on function public.get_my_admin_capabilities() from public;
grant execute on function public.get_my_admin_capabilities() to authenticated;

create or replace function public.block_member(target_member uuid)
returns void language plpgsql security definer set search_path = '' as $$
begin
    if (select auth.uid()) is null or not public.current_member_is_active() then
        raise exception 'An active member account is required' using errcode = '42501';
    end if;
    if target_member = (select auth.uid()) or not exists (select 1 from public.profiles p where p.id = target_member) then
        raise exception 'Invalid member';
    end if;
    insert into public.member_blocks(blocker_id, blocked_id) values ((select auth.uid()), target_member) on conflict do nothing;
end;
$$;
revoke all on function public.block_member(uuid) from public;
grant execute on function public.block_member(uuid) to authenticated;

create or replace function public.unblock_member(target_member uuid)
returns void language plpgsql security definer set search_path = '' as $$
begin
    if (select auth.uid()) is null or not public.current_member_is_active() then
        raise exception 'An active member account is required' using errcode = '42501';
    end if;
    delete from public.member_blocks where blocker_id = (select auth.uid()) and blocked_id = target_member;
end;
$$;
revoke all on function public.unblock_member(uuid) from public;
grant execute on function public.unblock_member(uuid) to authenticated;

comment on table public.content_reports is 'Member post reports, retained through post deletion and reviewed by authorized moderators.';
comment on table public.moderation_appeals is 'Member appeals for post moderation and active account suspensions.';
