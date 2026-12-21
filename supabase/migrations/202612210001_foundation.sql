-- EKUSApp foundation: profile and authorization vocabulary with RLS enabled.
create extension if not exists pgcrypto with schema extensions;

create type public.profile_visibility as enum ('public', 'private');
create type public.follow_state as enum ('pending', 'accepted');

create table public.profiles (
    id uuid primary key references auth.users(id) on delete cascade,
    username text not null unique,
    full_name text not null,
    course_department text not null,
    study_year smallint not null check (study_year between 1 and 12),
    bio text not null default '' check (char_length(bio) <= 500),
    avatar_object_key text,
    visibility public.profile_visibility not null default 'public',
    is_verified boolean not null default false,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    constraint profiles_username_format check (username = lower(username) and username ~ '^[a-z0-9_]{3,30}$'),
    constraint profiles_full_name_length check (char_length(btrim(full_name)) between 2 and 100),
    constraint profiles_course_length check (char_length(btrim(course_department)) between 2 and 120)
);
create index profiles_directory_name_idx on public.profiles using btree (lower(full_name));
create index profiles_directory_course_idx on public.profiles using btree (lower(course_department), study_year);

create table public.roles (
    id uuid primary key default extensions.gen_random_uuid(),
    code text not null unique check (code in ('super_admin', 'admin', 'member')),
    display_name text not null,
    created_at timestamptz not null default now()
);
create table public.permissions (
    id uuid primary key default extensions.gen_random_uuid(),
    code text not null unique,
    description text not null
);
create table public.role_permissions (
    role_id uuid not null references public.roles(id) on delete cascade,
    permission_id uuid not null references public.permissions(id) on delete cascade,
    primary key (role_id, permission_id)
);
create table public.member_roles (
    member_id uuid not null references public.profiles(id) on delete cascade,
    role_id uuid not null references public.roles(id) on delete restrict,
    assigned_by uuid references public.profiles(id) on delete set null,
    assigned_at timestamptz not null default now(),
    primary key (member_id, role_id)
);
create table public.official_positions (
    id uuid primary key default extensions.gen_random_uuid(),
    name text not null unique,
    description text not null default '',
    active boolean not null default true,
    created_at timestamptz not null default now()
);
create table public.position_permissions (
    position_id uuid not null references public.official_positions(id) on delete cascade,
    permission_id uuid not null references public.permissions(id) on delete cascade,
    primary key (position_id, permission_id)
);
create table public.member_position_assignments (
    id uuid primary key default extensions.gen_random_uuid(),
    member_id uuid not null references public.profiles(id) on delete cascade,
    position_id uuid not null references public.official_positions(id) on delete restrict,
    assigned_by uuid not null references public.profiles(id) on delete restrict,
    starts_at timestamptz not null default now(),
    ends_at timestamptz,
    check (ends_at is null or ends_at > starts_at)
);
create table public.member_permissions (
    member_id uuid not null references public.profiles(id) on delete cascade,
    permission_id uuid not null references public.permissions(id) on delete cascade,
    granted_by uuid not null references public.profiles(id) on delete restrict,
    granted_at timestamptz not null default now(),
    expires_at timestamptz,
    primary key (member_id, permission_id),
    check (expires_at is null or expires_at > granted_at)
);

create table public.follows (
    follower_id uuid not null references public.profiles(id) on delete cascade,
    followed_id uuid not null references public.profiles(id) on delete cascade,
    state public.follow_state not null default 'accepted',
    created_at timestamptz not null default now(),
    primary key (follower_id, followed_id),
    check (follower_id <> followed_id)
);
create index follows_followed_state_idx on public.follows(followed_id, state, follower_id);

insert into public.roles(code, display_name) values
    ('super_admin', 'Super Administrator'), ('admin', 'Administrator'), ('member', 'Member');
insert into public.permissions(code, description) values
    ('announcement.publish', 'Publish and schedule official announcements'),
    ('announcement.pin', 'Pin official announcements'),
    ('members.manage', 'Manage member accounts and referrals'),
    ('members.suspend', 'Temporarily suspend member accounts'),
    ('reports.review', 'Review reports and moderate content'),
    ('audit.read', 'Inspect administrative audit history'),
    ('roles.manage', 'Assign system roles and permissions'),
    ('accounts.verify', 'Verify official EKUSA accounts');
insert into public.role_permissions(role_id, permission_id)
select r.id, p.id from public.roles r cross join public.permissions p where r.code = 'super_admin';
insert into public.role_permissions(role_id, permission_id)
select r.id, p.id from public.roles r join public.permissions p on p.code in
('announcement.publish','announcement.pin','members.manage','members.suspend','reports.review','audit.read')
where r.code = 'admin';

create or replace function public.has_permission(permission_code text)
returns boolean language sql stable security definer
set search_path = ''
as $$
    select exists (
        select 1 from public.member_roles mr
        join public.roles r on r.id = mr.role_id
        join public.role_permissions rp on rp.role_id = r.id
        join public.permissions p on p.id = rp.permission_id
        where mr.member_id = (select auth.uid()) and p.code = permission_code
    ) or exists (
        select 1 from public.member_permissions mp
        join public.permissions p on p.id = mp.permission_id
        where mp.member_id = (select auth.uid()) and p.code = permission_code
          and (mp.expires_at is null or mp.expires_at > now())
    ) or exists (
        select 1 from public.member_position_assignments mpa
        join public.official_positions op on op.id = mpa.position_id and op.active
        join public.position_permissions pp on pp.position_id = op.id
        join public.permissions p on p.id = pp.permission_id
        where mpa.member_id = (select auth.uid()) and p.code = permission_code
          and mpa.starts_at <= now() and (mpa.ends_at is null or mpa.ends_at > now())
    );
$$;
revoke all on function public.has_permission(text) from public;
grant execute on function public.has_permission(text) to authenticated;

create or replace function public.is_private_profile(target_id uuid)
returns boolean language sql stable security definer
set search_path = ''
as $$
    select coalesce((select p.visibility = 'private' from public.profiles p where p.id = target_id), false)
$$;
revoke all on function public.is_private_profile(uuid) from public;
grant execute on function public.is_private_profile(uuid) to authenticated;

create or replace function public.create_member_profile()
returns trigger language plpgsql security definer
set search_path = ''
as $$
begin
    insert into public.profiles(id, username, full_name, course_department, study_year)
    values (
        new.id,
        lower(coalesce(new.raw_user_meta_data ->> 'username', 'member_' || left(replace(new.id::text, '-', ''), 12))),
        coalesce(new.raw_user_meta_data ->> 'full_name', 'New member'),
        coalesce(new.raw_user_meta_data ->> 'course_department', 'Not set'),
        coalesce((new.raw_user_meta_data ->> 'study_year')::smallint, 1)
    );
    insert into public.member_roles(member_id, role_id)
    select new.id, id from public.roles where code = 'member';
    return new;
end;
$$;
create trigger auth_user_profile_created after insert on auth.users
for each row execute function public.create_member_profile();

create or replace function public.set_profile_updated_at()
returns trigger language plpgsql set search_path = '' as $$
begin
    new.updated_at = now();
    return new;
end;
$$;
create trigger profiles_updated_at before update on public.profiles
for each row execute function public.set_profile_updated_at();

alter table public.profiles enable row level security;
alter table public.roles enable row level security;
alter table public.permissions enable row level security;
alter table public.role_permissions enable row level security;
alter table public.member_roles enable row level security;
alter table public.official_positions enable row level security;
alter table public.position_permissions enable row level security;
alter table public.member_position_assignments enable row level security;
alter table public.member_permissions enable row level security;
alter table public.follows enable row level security;

create policy profiles_select_visible on public.profiles for select to authenticated
using (
    id = (select auth.uid()) or visibility = 'public' or exists (
        select 1 from public.follows f
        where f.follower_id = (select auth.uid()) and f.followed_id = profiles.id and f.state = 'accepted'
    )
);
create policy profiles_insert_self on public.profiles for insert to authenticated
with check (id = (select auth.uid()) and is_verified = false);
create policy profiles_update_self on public.profiles for update to authenticated
using (id = (select auth.uid())) with check (id = (select auth.uid()));
revoke update on public.profiles from authenticated;
grant update (username, full_name, course_department, study_year, bio, avatar_object_key, visibility)
on public.profiles to authenticated;

create policy follows_select_related on public.follows for select to authenticated
using (follower_id = (select auth.uid()) or followed_id = (select auth.uid()));
create policy follows_insert_self on public.follows for insert to authenticated
with check (
    follower_id = (select auth.uid()) and follower_id <> followed_id and
    state = case
        when public.is_private_profile(followed_id)
        then 'pending'::public.follow_state
        else 'accepted'::public.follow_state
    end
);
create policy follows_delete_self on public.follows for delete to authenticated
using (follower_id = (select auth.uid()));
create policy follows_accept_target on public.follows for update to authenticated
using (followed_id = (select auth.uid())) with check (followed_id = (select auth.uid()));
revoke update on public.follows from authenticated;
grant update (state) on public.follows to authenticated;

create policy roles_read_authenticated on public.roles for select to authenticated using (true);
create policy permissions_read_authenticated on public.permissions for select to authenticated using (true);
create policy role_permissions_read_authenticated on public.role_permissions for select to authenticated using (true);
create policy member_roles_read_self_or_admin on public.member_roles for select to authenticated
using (member_id = (select auth.uid()) or (select public.has_permission('members.manage')));
create policy positions_read_authenticated on public.official_positions for select to authenticated
using (active or (select public.has_permission('roles.manage')));
create policy position_permissions_admin_read on public.position_permissions for select to authenticated
using ((select public.has_permission('roles.manage')));
create policy member_position_self_or_admin on public.member_position_assignments for select to authenticated
using (member_id = (select auth.uid()) or (select public.has_permission('roles.manage')));
create policy member_permissions_self_or_admin on public.member_permissions for select to authenticated
using (member_id = (select auth.uid()) or (select public.has_permission('roles.manage')));

grant select on public.profiles, public.roles, public.permissions, public.role_permissions, public.official_positions to authenticated;
grant update (username, full_name, course_department, study_year, bio, avatar_object_key, visibility) on public.profiles to authenticated;
grant select, insert, update, delete on public.follows to authenticated;
grant select on public.member_roles, public.position_permissions, public.member_position_assignments, public.member_permissions to authenticated;

comment on table public.profiles is 'Member-facing profile data. Profile visibility is enforced by RLS.';
comment on function public.has_permission(text) is 'Trusted permission check across role, position, and direct grants.';
