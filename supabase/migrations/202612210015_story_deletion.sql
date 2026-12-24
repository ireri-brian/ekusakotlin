-- Members may remove their own stories.
create policy image_statuses_delete_own on public.image_statuses for delete to authenticated
    using (author_id = auth.uid() and public.current_member_is_active());
grant delete on public.image_statuses to authenticated;
