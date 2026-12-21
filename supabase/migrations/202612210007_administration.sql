-- Permission-gated administration and temporary account suspensions.
create table public.account_suspensions (
    id uuid primary key default extensions.gen_random_uuid(),
    member_id uuid not null references public.profiles(id) on delete cascade,
    reason text not null check (char_length(btrim(reason)) between 10 and 500),
    starts_at timestamptz not null default now(),
    ends_at timestamptz not null,
    issued_by uuid not null references public.profiles(id) on delete restrict,
    lifted_at timestamptz,
    lifted_by uuid references public.profiles(id) on delete set null,
    check (ends_at > starts_at),
    check (lifted_at is not null or lifted_by is null)
);
create index account_suspensions_member_history_idx on public.account_suspensions(member_id, starts_at desc);
create unique index account_suspensions_one_unlifted_idx on public.account_suspensions(member_id) where lifted_at is null;
alter table public.account_suspensions enable row level security;

create or replace function public.current_member_is_active()
returns boolean language sql stable security definer set search_path = '' as $$
    select (select auth.uid()) is not null and not exists (
        select 1 from public.account_suspensions s where s.member_id = (select auth.uid())
          and s.lifted_at is null and s.starts_at <= now() and s.ends_at > now()
    )
$$;
revoke all on function public.current_member_is_active() from public;
grant execute on function public.current_member_is_active() to authenticated;

create policy account_suspensions_read_own on public.account_suspensions for select to authenticated
using (member_id = (select auth.uid()));
grant select on public.account_suspensions to authenticated;

-- All existing and future privileged permission checks become inactive while suspended.
create or replace function public.has_permission(permission_code text)
returns boolean language sql stable security definer set search_path = '' as $$
    select public.current_member_is_active() and (
        exists (select 1 from public.member_roles mr join public.roles r on r.id = mr.role_id
            join public.role_permissions rp on rp.role_id = r.id join public.permissions p on p.id = rp.permission_id
            where mr.member_id = (select auth.uid()) and p.code = permission_code)
        or exists (select 1 from public.member_permissions mp join public.permissions p on p.id = mp.permission_id
            where mp.member_id = (select auth.uid()) and p.code = permission_code
              and (mp.expires_at is null or mp.expires_at > now()))
        or exists (select 1 from public.member_position_assignments mpa
            join public.official_positions op on op.id = mpa.position_id and op.active
            join public.position_permissions pp on pp.position_id = op.id join public.permissions p on p.id = pp.permission_id
            where mpa.member_id = (select auth.uid()) and p.code = permission_code
              and mpa.starts_at <= now() and (mpa.ends_at is null or mpa.ends_at > now()))
    )
$$;
revoke all on function public.has_permission(text) from public;
grant execute on function public.has_permission(text) to authenticated;

create or replace function public.current_user_is_super_admin()
returns boolean language sql stable security definer set search_path = '' as $$
    select exists (select 1 from public.member_roles mr join public.roles r on r.id = mr.role_id
        where mr.member_id = (select auth.uid()) and r.code = 'super_admin')
$$;
revoke all on function public.current_user_is_super_admin() from public;

create or replace function public.get_my_admin_capabilities()
returns table (
    can_manage_members boolean, can_suspend_members boolean, can_verify_accounts boolean,
    can_manage_roles boolean, can_read_audit boolean, is_super_admin boolean,
    is_suspended boolean, suspension_reason text, suspension_ends_at timestamptz
)
language sql stable security definer set search_path = '' as $$
    select public.has_permission('members.manage'), public.has_permission('members.suspend'),
        public.current_user_is_super_admin() and public.has_permission('accounts.verify'),
        public.current_user_is_super_admin() and public.has_permission('roles.manage'),
        public.has_permission('audit.read'), public.current_user_is_super_admin(),
        s.id is not null, s.reason, s.ends_at
    from (select 1) singleton
    left join lateral (select x.id, x.reason, x.ends_at from public.account_suspensions x
        where x.member_id = (select auth.uid()) and x.lifted_at is null and x.starts_at <= now() and x.ends_at > now()
        order by x.starts_at desc limit 1) s on true
    where (select auth.uid()) is not null
$$;
revoke all on function public.get_my_admin_capabilities() from public;
grant execute on function public.get_my_admin_capabilities() to authenticated;

create or replace function public.admin_search_members(search_text text, page_size integer default 30)
returns table (
    id uuid, username text, full_name text, course_department text, study_year smallint, is_verified boolean,
    role_codes text[], position_ids uuid[], position_names text[], direct_permission_codes text[], suspension_id uuid,
    suspension_reason text, suspension_ends_at timestamptz
)
language plpgsql stable security definer set search_path = '' as $$
declare clean_search text := lower(btrim(coalesce(search_text, '')));
begin
    if not (public.has_permission('members.manage') or public.has_permission('accounts.verify')
        or public.has_permission('members.suspend')
        or (public.current_user_is_super_admin() and public.has_permission('roles.manage'))) then
        raise exception 'Not authorized to search members' using errcode = '42501';
    end if;
    if char_length(clean_search) < 2 then raise exception 'Enter at least two characters'; end if;
    return query
    select p.id, p.username, p.full_name, p.course_department, p.study_year, p.is_verified,
        coalesce((select array_agg(distinct r.code order by r.code) from public.member_roles mr
            join public.roles r on r.id = mr.role_id where mr.member_id = p.id), '{}'::text[]),
        coalesce((select array_agg(distinct op.id order by op.id) from public.member_position_assignments mpa
            join public.official_positions op on op.id = mpa.position_id where mpa.member_id = p.id
              and mpa.starts_at <= now() and (mpa.ends_at is null or mpa.ends_at > now())), '{}'::uuid[]),
        coalesce((select array_agg(distinct op.name order by op.name) from public.member_position_assignments mpa
            join public.official_positions op on op.id = mpa.position_id where mpa.member_id = p.id
              and mpa.starts_at <= now() and (mpa.ends_at is null or mpa.ends_at > now())), '{}'::text[]),
        case when public.current_user_is_super_admin() then coalesce((select array_agg(permission.code order by permission.code) from public.member_permissions mp
            join public.permissions permission on permission.id = mp.permission_id where mp.member_id = p.id
              and (mp.expires_at is null or mp.expires_at > now())), '{}'::text[]) else '{}'::text[] end,
        suspension.id, suspension.reason, suspension.ends_at
    from public.profiles p
    left join lateral (select s.id, s.reason, s.ends_at from public.account_suspensions s
        where s.member_id = p.id and s.lifted_at is null and s.starts_at <= now() and s.ends_at > now()
        order by s.starts_at desc limit 1) suspension on true
    where lower(p.full_name) like '%' || clean_search || '%'
        or lower(p.username) like '%' || clean_search || '%'
        or lower(p.course_department) like '%' || clean_search || '%'
    order by lower(p.full_name), p.id limit greatest(1, least(coalesce(page_size, 30), 50));
end;
$$;
revoke all on function public.admin_search_members(text, integer) from public;
grant execute on function public.admin_search_members(text, integer) to authenticated;

create or replace function public.admin_set_member_verified(target_member uuid, should_verify boolean)
returns void language plpgsql security definer set search_path = '' as $$
declare actor uuid := (select auth.uid());
begin
    if actor is null or not public.current_member_is_active() or not public.current_user_is_super_admin()
       or not public.has_permission('accounts.verify') then
        raise exception 'Not authorized to verify accounts' using errcode = '42501';
    end if;
    update public.profiles set is_verified = should_verify where id = target_member;
    if not found then raise exception 'Member not found'; end if;
    insert into public.admin_audit_logs(actor_id, action, resource_type, resource_id, details)
    values (actor, case when should_verify then 'account.verified' else 'account.unverified' end,
        'member', target_member, jsonb_build_object('verified', should_verify));
end;
$$;
revoke all on function public.admin_set_member_verified(uuid, boolean) from public;
grant execute on function public.admin_set_member_verified(uuid, boolean) to authenticated;

create or replace function public.admin_suspend_member(target_member uuid, reason_text text, duration_days integer)
returns uuid language plpgsql security definer set search_path = '' as $$
declare actor uuid := (select auth.uid()); new_suspension uuid; suspension_end timestamptz;
begin
    if actor is null or not public.has_permission('members.suspend') then
        raise exception 'Not authorized to suspend members' using errcode = '42501';
    end if;
    if target_member is null or target_member = actor or char_length(btrim(coalesce(reason_text, ''))) not between 10 and 500
       or duration_days is null
       or duration_days not between 1 and 365 then
        raise exception 'Provide a reason of 10 to 500 characters and an expiry within one year';
    end if;
    suspension_end := now() + make_interval(days => duration_days);
    if not exists (select 1 from public.profiles p where p.id = target_member) then raise exception 'Member not found'; end if;
    if not public.current_user_is_super_admin() and exists (select 1 from public.member_roles mr
        join public.roles r on r.id = mr.role_id where mr.member_id = target_member and r.code = 'super_admin') then
        raise exception 'Only a Super Administrator can suspend a Super Administrator' using errcode = '42501';
    end if;
    update public.account_suspensions s set lifted_at = s.ends_at
    where s.member_id = target_member and s.lifted_at is null and s.ends_at <= now();
    insert into public.account_suspensions(member_id, reason, ends_at, issued_by)
    values (target_member, btrim(reason_text), suspension_end, actor) returning id into new_suspension;
    insert into public.admin_audit_logs(actor_id, action, resource_type, resource_id, details)
    values (actor, 'member.suspended', 'member', target_member,
        jsonb_build_object('suspension_id', new_suspension, 'reason', btrim(reason_text), 'ends_at', suspension_end));
    return new_suspension;
end;
$$;
revoke all on function public.admin_suspend_member(uuid, text, integer) from public;
grant execute on function public.admin_suspend_member(uuid, text, integer) to authenticated;

create or replace function public.admin_lift_member_suspension(target_suspension uuid)
returns void language plpgsql security definer set search_path = '' as $$
declare actor uuid := (select auth.uid()); affected_member uuid;
begin
    if actor is null or not public.has_permission('members.suspend') then
        raise exception 'Not authorized to lift suspensions' using errcode = '42501';
    end if;
    select s.member_id into affected_member from public.account_suspensions s
    where s.id = target_suspension and s.lifted_at is null and s.ends_at > now();
    if affected_member is null then raise exception 'Active suspension not found'; end if;
    if not public.current_user_is_super_admin() and exists (select 1 from public.member_roles mr
        join public.roles r on r.id = mr.role_id where mr.member_id = affected_member and r.code = 'super_admin') then
        raise exception 'Only a Super Administrator can lift a Super Administrator suspension' using errcode = '42501';
    end if;
    update public.account_suspensions set lifted_at = now(), lifted_by = actor where id = target_suspension;
    insert into public.admin_audit_logs(actor_id, action, resource_type, resource_id, details)
    values (actor, 'member.suspension_lifted', 'member', affected_member, jsonb_build_object('suspension_id', target_suspension));
end;
$$;
revoke all on function public.admin_lift_member_suspension(uuid) from public;
grant execute on function public.admin_lift_member_suspension(uuid) to authenticated;

create or replace function public.admin_set_member_role(target_member uuid, role_code text, should_assign boolean)
returns void language plpgsql security definer set search_path = '' as $$
declare actor uuid := (select auth.uid()); selected_role uuid;
begin
    if actor is null or not public.current_member_is_active() or not public.current_user_is_super_admin() then
        raise exception 'Only an active Super Administrator can manage system roles' using errcode = '42501';
    end if;
    if target_member is null or role_code is null or should_assign is null or role_code not in ('admin', 'super_admin')
       or (target_member = actor and role_code = 'super_admin' and not should_assign) then
        raise exception 'Invalid role change';
    end if;
    select r.id into selected_role from public.roles r where r.code = role_code;
    if selected_role is null or not exists (select 1 from public.profiles p where p.id = target_member) then raise exception 'Member or role not found'; end if;
    if role_code = 'super_admin' then perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtext('ekusapp-super-admins')); end if;
    if should_assign then
        insert into public.member_roles(member_id, role_id, assigned_by) values (target_member, selected_role, actor)
        on conflict (member_id, role_id) do update set assigned_by = excluded.assigned_by, assigned_at = now();
    else
        if role_code = 'super_admin' and (select count(*) from public.member_roles mr
            join public.roles r on r.id = mr.role_id where r.code = 'super_admin') <= 1 then
            raise exception 'At least one Super Administrator must remain';
        end if;
        delete from public.member_roles mr where mr.member_id = target_member and mr.role_id = selected_role;
    end if;
    insert into public.admin_audit_logs(actor_id, action, resource_type, resource_id, details)
    values (actor, case when should_assign then 'role.assigned' else 'role.removed' end,
        'member', target_member, jsonb_build_object('role', role_code));
end;
$$;
revoke all on function public.admin_set_member_role(uuid, text, boolean) from public;
grant execute on function public.admin_set_member_role(uuid, text, boolean) to authenticated;

create or replace function public.admin_set_member_permission(
    target_member uuid, permission_code text, should_grant boolean, expires_in_days integer default null
)
returns void language plpgsql security definer set search_path = '' as $$
declare actor uuid := (select auth.uid()); selected_permission uuid; expiry timestamptz;
begin
    if actor is null or not public.current_member_is_active() or not public.current_user_is_super_admin() then
        raise exception 'Only an active Super Administrator can manage individual permissions' using errcode = '42501';
    end if;
    if target_member is null or permission_code is null or should_grant is null
       or (expires_in_days is not null and expires_in_days not between 1 and 3650) then
        raise exception 'Invalid individual permission change';
    end if;
    if permission_code in ('accounts.verify', 'roles.manage') then
        raise exception 'Account verification and system-role management are reserved for Super Administrators';
    end if;
    select p.id into selected_permission from public.permissions p where p.code = permission_code;
    if selected_permission is null or not exists (select 1 from public.profiles p where p.id = target_member) then
        raise exception 'Member or permission not found';
    end if;
    if should_grant then
        expiry := case when expires_in_days is null then null else now() + make_interval(days => expires_in_days) end;
        insert into public.member_permissions(member_id, permission_id, granted_by, granted_at, expires_at)
        values (target_member, selected_permission, actor, now(), expiry)
        on conflict (member_id, permission_id) do update set
            granted_by = excluded.granted_by, granted_at = excluded.granted_at, expires_at = excluded.expires_at;
    else
        delete from public.member_permissions mp where mp.member_id = target_member and mp.permission_id = selected_permission;
    end if;
    insert into public.admin_audit_logs(actor_id, action, resource_type, resource_id, details)
    values (actor, case when should_grant then 'permission.granted' else 'permission.removed' end,
        'member', target_member, jsonb_build_object('permission', permission_code, 'expires_at', expiry));
end;
$$;
revoke all on function public.admin_set_member_permission(uuid, text, boolean, integer) from public;
grant execute on function public.admin_set_member_permission(uuid, text, boolean, integer) to authenticated;

create or replace function public.admin_save_official_position(
    target_position uuid, position_name text, position_description text, position_active boolean
)
returns uuid language plpgsql security definer set search_path = '' as $$
declare actor uuid := (select auth.uid()); saved_id uuid;
begin
    if actor is null or not public.current_member_is_active() or not public.current_user_is_super_admin() then
        raise exception 'Only an active Super Administrator can manage official positions' using errcode = '42501';
    end if;
    if char_length(btrim(coalesce(position_name, ''))) not between 3 and 100
       or char_length(coalesce(position_description, '')) > 500 or position_active is null then
        raise exception 'Position name must be 3 to 100 characters and description at most 500 characters';
    end if;
    if target_position is null then
        insert into public.official_positions(name, description, active)
        values (btrim(position_name), btrim(coalesce(position_description, '')), position_active) returning id into saved_id;
    else
        update public.official_positions set name = btrim(position_name),
            description = btrim(coalesce(position_description, '')), active = position_active
        where id = target_position returning id into saved_id;
        if saved_id is null then raise exception 'Position not found'; end if;
    end if;
    if not position_active then
        update public.member_position_assignments set ends_at = now()
        where position_id = saved_id and starts_at <= now() and ends_at is null;
    end if;
    insert into public.admin_audit_logs(actor_id, action, resource_type, resource_id, details)
    values (actor, case when target_position is null then 'position.created' else 'position.updated' end,
        'official_position', saved_id, jsonb_build_object('name', btrim(position_name), 'active', position_active));
    return saved_id;
end;
$$;
revoke all on function public.admin_save_official_position(uuid, text, text, boolean) from public;
grant execute on function public.admin_save_official_position(uuid, text, text, boolean) to authenticated;

create or replace function public.admin_set_position_permission(target_position uuid, permission_code text, should_grant boolean)
returns void language plpgsql security definer set search_path = '' as $$
declare actor uuid := (select auth.uid()); selected_permission uuid;
begin
    if actor is null or not public.current_member_is_active() or not public.current_user_is_super_admin() then
        raise exception 'Only an active Super Administrator can manage position permissions' using errcode = '42501';
    end if;
    if should_grant is null then raise exception 'A permission change is required'; end if;
    if permission_code in ('accounts.verify', 'roles.manage') then
        raise exception 'Account verification and system-role management are reserved for Super Administrators';
    end if;
    select p.id into selected_permission from public.permissions p where p.code = permission_code;
    if selected_permission is null or not exists (select 1 from public.official_positions op where op.id = target_position) then
        raise exception 'Position or permission not found';
    end if;
    if should_grant then
        insert into public.position_permissions(position_id, permission_id) values (target_position, selected_permission) on conflict do nothing;
    else
        delete from public.position_permissions pp where pp.position_id = target_position and pp.permission_id = selected_permission;
    end if;
    insert into public.admin_audit_logs(actor_id, action, resource_type, resource_id, details)
    values (actor, case when should_grant then 'position.permission_granted' else 'position.permission_removed' end,
        'official_position', target_position, jsonb_build_object('permission', permission_code));
end;
$$;
revoke all on function public.admin_set_position_permission(uuid, text, boolean) from public;
grant execute on function public.admin_set_position_permission(uuid, text, boolean) to authenticated;

create or replace function public.admin_set_member_position(target_member uuid, target_position uuid, should_assign boolean)
returns void language plpgsql security definer set search_path = '' as $$
declare actor uuid := (select auth.uid()); position_title text;
begin
    if actor is null or not public.current_member_is_active() or not public.current_user_is_super_admin() then
        raise exception 'Only an active Super Administrator can assign official positions' using errcode = '42501';
    end if;
    if target_member is null or target_position is null or should_assign is null then raise exception 'A member, position, and assignment state are required'; end if;
    select op.name into position_title from public.official_positions op
    where op.id = target_position and (op.active or not should_assign);
    if position_title is null or not exists (select 1 from public.profiles p where p.id = target_member) then
        raise exception 'Member or active position not found';
    end if;
    if should_assign then
        update public.member_position_assignments set ends_at = now()
        where member_id = target_member and position_id = target_position and starts_at <= now() and ends_at is null;
        insert into public.member_position_assignments(member_id, position_id, assigned_by)
        values (target_member, target_position, actor);
    else
        update public.member_position_assignments set ends_at = now()
        where member_id = target_member and position_id = target_position and starts_at <= now() and ends_at is null;
    end if;
    insert into public.admin_audit_logs(actor_id, action, resource_type, resource_id, details)
    values (actor, case when should_assign then 'position.assigned' else 'position.removed' end,
        'member', target_member, jsonb_build_object('position_id', target_position, 'position_name', position_title));
end;
$$;
revoke all on function public.admin_set_member_position(uuid, uuid, boolean) from public;
grant execute on function public.admin_set_member_position(uuid, uuid, boolean) to authenticated;

create or replace function public.admin_list_positions()
returns table (id uuid, name text, description text, active boolean, permission_codes text[])
language plpgsql stable security definer set search_path = '' as $$
begin
    if not public.current_user_is_super_admin() or not public.current_member_is_active() then
        raise exception 'Only an active Super Administrator can view position management' using errcode = '42501';
    end if;
    return query select op.id, op.name, op.description, op.active,
        coalesce((select array_agg(p.code order by p.code) from public.position_permissions pp
            join public.permissions p on p.id = pp.permission_id where pp.position_id = op.id), '{}'::text[])
    from public.official_positions op order by lower(op.name), op.id;
end;
$$;
revoke all on function public.admin_list_positions() from public;
grant execute on function public.admin_list_positions() to authenticated;

create or replace function public.admin_get_permission_catalog()
returns table (code text, description text)
language sql stable security definer set search_path = '' as $$
    select p.code, p.description from public.permissions p
    where p.code not in ('accounts.verify', 'roles.manage')
      and public.current_user_is_super_admin() and public.current_member_is_active() order by p.code
$$;
revoke all on function public.admin_get_permission_catalog() from public;
grant execute on function public.admin_get_permission_catalog() to authenticated;

create or replace function public.admin_get_audit_logs(page_size integer default 50)
returns table (id uuid, actor_name text, action text, resource_type text, resource_id uuid, details_text text, created_at timestamptz)
language plpgsql stable security definer set search_path = '' as $$
begin
    if not public.has_permission('audit.read') then
        raise exception 'Not authorized to read administrative history' using errcode = '42501';
    end if;
    return query select a.id, coalesce(p.full_name, 'Former administrator'), a.action,
        a.resource_type, a.resource_id, a.details::text, a.created_at
    from public.admin_audit_logs a left join public.profiles p on p.id = a.actor_id
    order by a.created_at desc, a.id desc limit greatest(1, least(coalesce(page_size, 50), 100));
end;
$$;
revoke all on function public.admin_get_audit_logs(integer) from public;
grant execute on function public.admin_get_audit_logs(integer) to authenticated;

comment on table public.account_suspensions is 'Temporary account restrictions with auditable early lifting.';

-- Enforce suspension state in policies for direct client writes.
drop policy follows_insert_self on public.follows;
create policy follows_insert_self on public.follows for insert to authenticated
with check (follower_id = (select auth.uid()) and follower_id <> followed_id
    and (select public.current_member_is_active()) and state = case
        when public.is_private_profile(followed_id) then 'pending'::public.follow_state
        else 'accepted'::public.follow_state end);
drop policy follows_accept_target on public.follows;
create policy follows_accept_target on public.follows for update to authenticated
using (followed_id = (select auth.uid()))
with check (followed_id = (select auth.uid()) and (select public.current_member_is_active()));

drop policy posts_create_self on public.posts;
create policy posts_create_self on public.posts for insert to authenticated
with check (author_id = (select auth.uid()) and (select public.current_member_is_active()));
drop policy posts_edit_self on public.posts;
create policy posts_edit_self on public.posts for update to authenticated
using (author_id = (select auth.uid()) and (select public.current_member_is_active()))
with check (author_id = (select auth.uid()) and (select public.current_member_is_active()));
drop policy post_likes_add_self on public.post_likes;
create policy post_likes_add_self on public.post_likes for insert to authenticated
with check (member_id = (select auth.uid()) and (select public.current_member_is_active()) and (select public.can_view_post(post_id)));
drop policy post_comments_add_self on public.post_comments;
create policy post_comments_add_self on public.post_comments for insert to authenticated
with check (author_id = (select auth.uid()) and (select public.current_member_is_active()) and (select public.can_comment_on_post(post_id)));
drop policy post_comments_edit_self on public.post_comments;
create policy post_comments_edit_self on public.post_comments for update to authenticated
using (author_id = (select auth.uid()) and (select public.current_member_is_active()))
with check (author_id = (select auth.uid()) and (select public.current_member_is_active()));
drop policy post_bookmarks_owner on public.post_bookmarks;
create policy post_bookmarks_owner on public.post_bookmarks for all to authenticated
using (member_id = (select auth.uid()))
with check (member_id = (select auth.uid()) and (select public.current_member_is_active()) and (select public.can_view_post(post_id)));
drop policy post_reposts_add_self on public.post_reposts;
create policy post_reposts_add_self on public.post_reposts for insert to authenticated
with check (member_id = (select auth.uid()) and (select public.current_member_is_active()) and (select public.can_view_post(post_id)));

drop policy announcement_comments_add on public.announcement_comments;
create policy announcement_comments_add on public.announcement_comments for insert to authenticated
with check (author_id = (select auth.uid()) and (select public.current_member_is_active()) and exists (
    select 1 from public.announcements a where a.id = announcement_id and a.published_at is not null and a.removed_at is null
));
drop policy messages_member_send on public.messages;
create policy messages_member_send on public.messages for insert to authenticated
with check (sender_id = (select auth.uid()) and (select public.current_member_is_active()) and kind = 'text'
    and (select public.can_send_message(conversation_id)) and (reply_to is null or exists (
        select 1 from public.messages parent where parent.id = messages.reply_to and parent.conversation_id = messages.conversation_id
    )));
drop policy message_reactions_add_self on public.message_reactions;
create policy message_reactions_add_self on public.message_reactions for insert to authenticated
with check (member_id = (select auth.uid()) and (select public.current_member_is_active()) and exists (
    select 1 from public.messages m where m.id = message_id and m.deleted_for_everyone_at is null
      and public.is_conversation_member(m.conversation_id)
));

create or replace function public.can_comment_on_post(target_post_id uuid)
returns boolean language sql stable security definer set search_path = '' as $$
    select public.current_member_is_active() and exists (select 1 from public.posts p
        where p.id = target_post_id and public.can_view_post(p.id)
          and (p.author_id = (select auth.uid()) or p.comment_policy = 'everyone'
            or (p.comment_policy = 'followers' and exists (select 1 from public.follows f
                where f.follower_id = (select auth.uid()) and f.followed_id = p.author_id and f.state = 'accepted'))))
$$;
revoke all on function public.can_comment_on_post(uuid) from public;
grant execute on function public.can_comment_on_post(uuid) to authenticated;

create or replace function public.is_conversation_member(target_conversation uuid)
returns boolean language sql stable security definer set search_path = '' as $$
    select public.current_member_is_active() and exists (select 1 from public.conversation_members cm
        where cm.conversation_id = target_conversation and cm.member_id = (select auth.uid()) and cm.left_at is null)
$$;
revoke all on function public.is_conversation_member(uuid) from public;
grant execute on function public.is_conversation_member(uuid) to authenticated;

create or replace function public.can_send_message(target_conversation uuid)
returns boolean language sql stable security definer set search_path = '' as $$
    select public.current_member_is_active() and public.is_conversation_member(target_conversation) and exists (
        select 1 from public.conversations c where c.id = target_conversation and (c.kind = 'group' or not exists (
            select 1 from public.conversation_members other where other.conversation_id = c.id
              and other.member_id <> (select auth.uid()) and other.left_at is null and exists (
                select 1 from public.member_blocks b where (b.blocker_id = other.member_id and b.blocked_id = (select auth.uid()))
                    or (b.blocker_id = (select auth.uid()) and b.blocked_id = other.member_id)
              )
        ))
    )
$$;
revoke all on function public.can_send_message(uuid) from public;
grant execute on function public.can_send_message(uuid) to authenticated;

create or replace function public.get_conversation_inbox()
returns table (
    conversation_id uuid, kind public.conversation_kind, title text, avatar_object_key text,
    last_message_at timestamptz, latest_body text, other_member_id uuid, other_name text,
    other_username text, unread_count bigint, member_count bigint
)
language sql stable security definer set search_path = '' as $$
    select c.id, c.kind, c.title, c.avatar_object_key, c.last_message_at, latest.body,
        other_member.member_id, coalesce(other_profile.full_name, ''), coalesce(other_profile.username, ''),
        (select count(*) from public.messages unread where unread.conversation_id = c.id
            and unread.sender_id <> (select auth.uid()) and unread.deleted_for_everyone_at is null
            and (mine.last_read_at is null or unread.sent_at > mine.last_read_at)),
        (select count(*) from public.conversation_members active_member
            where active_member.conversation_id = c.id and active_member.left_at is null)
    from public.conversations c
    join public.conversation_members mine on mine.conversation_id = c.id
        and mine.member_id = (select auth.uid()) and mine.left_at is null
    left join lateral (select cm.member_id from public.conversation_members cm
        where cm.conversation_id = c.id and cm.member_id <> (select auth.uid()) and cm.left_at is null
        order by cm.joined_at limit 1) other_member on c.kind = 'direct'
    left join public.profiles other_profile on other_profile.id = other_member.member_id
    left join lateral (select m.body from public.messages m where m.conversation_id = c.id
        order by m.sent_at desc, m.id desc limit 1) latest on true
    where (select auth.uid()) is not null and public.current_member_is_active()
    order by c.last_message_at desc nulls last, c.created_at desc
$$;
revoke all on function public.get_conversation_inbox() from public;
grant execute on function public.get_conversation_inbox() to authenticated;

create or replace function public.create_direct_conversation(other_member uuid)
returns uuid language plpgsql security definer set search_path = '' as $$
declare me uuid := (select auth.uid()); conv_id uuid; pair_key text;
begin
    if me is null or not public.current_member_is_active() or other_member is null or me = other_member
       or not exists (select 1 from public.profiles p where p.id = other_member) then
        raise exception 'Invalid conversation member or suspended account' using errcode = '42501';
    end if;
    if exists (select 1 from public.member_blocks b where (b.blocker_id = me and b.blocked_id = other_member)
        or (b.blocker_id = other_member and b.blocked_id = me)) then
        raise exception 'Direct messaging is unavailable between these accounts' using errcode = '42501';
    end if;
    pair_key := least(me::text, other_member::text) || ':' || greatest(me::text, other_member::text);
    insert into public.conversations(kind, direct_key, created_by) values ('direct', pair_key, me)
    on conflict (direct_key) do update set updated_at = public.conversations.updated_at returning id into conv_id;
    insert into public.conversation_members(conversation_id, member_id, role)
    values (conv_id, me, 'member'), (conv_id, other_member, 'member') on conflict (conversation_id, member_id) do update set left_at = null;
    return conv_id;
end;
$$;
revoke all on function public.create_direct_conversation(uuid) from public;
grant execute on function public.create_direct_conversation(uuid) to authenticated;

create or replace function public.create_group_conversation(group_title text, invitees uuid[])
returns uuid language plpgsql security definer set search_path = '' as $$
declare me uuid := (select auth.uid()); conv_id uuid;
begin
    if me is null or not public.current_member_is_active() or char_length(btrim(group_title)) not between 2 and 80
       or coalesce(array_length(invitees, 1), 0) > 99 then
        raise exception 'Invalid group details or suspended account' using errcode = '42501';
    end if;
    if exists (select 1 from unnest(coalesce(invitees, '{}'::uuid[])) requested(id)
        where not exists (select 1 from public.profiles p where p.id = requested.id)) then raise exception 'A group member does not exist'; end if;
    insert into public.conversations(kind, created_by, title) values ('group', me, btrim(group_title)) returning id into conv_id;
    insert into public.conversation_members(conversation_id, member_id, role)
    select conv_id, members.id, case when members.id = me then 'admin'::public.conversation_member_role else 'member'::public.conversation_member_role end
    from (select me as id union select unnest(coalesce(invitees, '{}'::uuid[]))) members on conflict do nothing;
    return conv_id;
end;
$$;
revoke all on function public.create_group_conversation(text, uuid[]) from public;
grant execute on function public.create_group_conversation(text, uuid[]) to authenticated;

create or replace function public.add_group_member(target_conversation uuid, new_member uuid)
returns void language plpgsql security definer set search_path = '' as $$
begin
    if not public.current_member_is_active() or not exists (select 1 from public.conversations c
        join public.conversation_members cm on cm.conversation_id = c.id
        where c.id = target_conversation and c.kind = 'group' and cm.member_id = (select auth.uid())
          and cm.role = 'admin' and cm.left_at is null)
       or not exists (select 1 from public.profiles p where p.id = new_member) then
        raise exception 'Not authorized to manage this group' using errcode = '42501';
    end if;
    insert into public.conversation_members(conversation_id, member_id, role) values (target_conversation, new_member, 'member')
    on conflict (conversation_id, member_id) do update set left_at = null, joined_at = now();
end;
$$;
revoke all on function public.add_group_member(uuid, uuid) from public;
grant execute on function public.add_group_member(uuid, uuid) to authenticated;

create or replace function public.remove_group_member(target_conversation uuid, target_member uuid)
returns void language plpgsql security definer set search_path = '' as $$
declare actor_role public.conversation_member_role;
begin
    if not public.current_member_is_active() then raise exception 'Suspended accounts cannot manage group membership' using errcode = '42501'; end if;
    select cm.role into actor_role from public.conversation_members cm join public.conversations c on c.id = cm.conversation_id
    where c.id = target_conversation and c.kind = 'group' and cm.member_id = (select auth.uid()) and cm.left_at is null;
    if actor_role is null or (target_member <> (select auth.uid()) and actor_role <> 'admin') then
        raise exception 'Not authorized to remove this member' using errcode = '42501';
    end if;
    if target_member = (select auth.uid()) and actor_role = 'admin' and not exists (
        select 1 from public.conversation_members cm where cm.conversation_id = target_conversation
          and cm.role = 'admin' and cm.member_id <> target_member and cm.left_at is null
    ) then raise exception 'Transfer group admin before leaving'; end if;
    update public.conversation_members set left_at = now()
    where conversation_id = target_conversation and member_id = target_member and left_at is null;
end;
$$;
revoke all on function public.remove_group_member(uuid, uuid) from public;
grant execute on function public.remove_group_member(uuid, uuid) to authenticated;

create or replace function public.rename_group(target_conversation uuid, new_title text)
returns void language plpgsql security definer set search_path = '' as $$
begin
    if char_length(btrim(new_title)) not between 2 and 80 or not public.current_member_is_active() or not exists (
        select 1 from public.conversations c join public.conversation_members cm on cm.conversation_id = c.id
        where c.id = target_conversation and c.kind = 'group' and cm.member_id = (select auth.uid())
          and cm.role = 'admin' and cm.left_at is null
    ) then raise exception 'Not authorized to rename this group' using errcode = '42501'; end if;
    update public.conversations set title = btrim(new_title), updated_at = now() where id = target_conversation;
end;
$$;
revoke all on function public.rename_group(uuid, text) from public;
grant execute on function public.rename_group(uuid, text) to authenticated;
