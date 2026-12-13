-- migration recopiée depuis la base (appliquée le 24/11/2026), versionnée le 13/12/2026
create or replace function public.copilote_maj() returns trigger language plpgsql set search_path to 'public' as $$
begin new.maj := clock_timestamp(); return new; end $$;
create trigger copilote_souvenirs_maj before insert or update on public.copilote_souvenirs for each row execute function public.copilote_maj();
revoke all on function public.copilote_maj() from public, anon, authenticated;
