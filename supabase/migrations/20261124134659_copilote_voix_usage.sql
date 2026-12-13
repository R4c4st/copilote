-- migration recopiée depuis la base (appliquée le 24/11/2026), versionnée le 13/12/2026
create table if not exists public.copilote_voix_usage (
  mois text primary key,
  hd integer not null default 0,
  style integer not null default 0
);
alter table public.copilote_voix_usage enable row level security;

create or replace function public.copilote_voix_compte(p_mois text, p_mode text, p_n integer)
returns void
language plpgsql
security definer
set search_path = public
as $$
begin
  if p_mode = 'style' then
    insert into copilote_voix_usage (mois, style) values (p_mois, greatest(p_n, 0))
    on conflict (mois) do update set style = copilote_voix_usage.style + greatest(p_n, 0);
  else
    insert into copilote_voix_usage (mois, hd) values (p_mois, greatest(p_n, 0))
    on conflict (mois) do update set hd = copilote_voix_usage.hd + greatest(p_n, 0);
  end if;
end;
$$;
revoke all on function public.copilote_voix_compte(text, text, integer) from public, anon, authenticated;
grant execute on function public.copilote_voix_compte(text, text, integer) to service_role;
