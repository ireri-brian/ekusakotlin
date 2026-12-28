alter table public.profiles add column if not exists cover_object_key text;
grant update (cover_object_key) on public.profiles to authenticated;

create or replace function public.check_owned_image() returns trigger
language plpgsql security definer set search_path = '' as $$
declare image_key text; owner uuid;
begin
    if tg_table_name = 'profiles' then
        owner := new.id;
        if new.avatar_object_key is not null and not exists (
            select 1 from public.image_assets a where a.object_key = new.avatar_object_key and a.owner_id = owner
        ) then raise exception 'Avatar image does not belong to this member'; end if;
        image_key := new.cover_object_key;
    else
        image_key := new.image_object_key;
        owner := new.author_id;
    end if;
    if image_key is not null and not exists (
        select 1 from public.image_assets a where a.object_key = image_key and a.owner_id = owner
    ) then raise exception 'Image does not belong to this member'; end if;
    return new;
end;
$$;
revoke all on function public.check_owned_image() from public;
drop trigger if exists profiles_check_image on public.profiles;
create trigger profiles_check_image before update of avatar_object_key, cover_object_key
    on public.profiles for each row execute function public.check_owned_image();
