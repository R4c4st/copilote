-- compteur mensuel des voix Mistral, à part de « hd » (Google HD) et « style »
alter table public.copilote_voix_usage add column if not exists mistral integer not null default 0;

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
  elsif p_mode = 'mistral' then
    insert into copilote_voix_usage (mois, mistral) values (p_mois, greatest(p_n, 0))
    on conflict (mois) do update set mistral = copilote_voix_usage.mistral + greatest(p_n, 0);
  else
    insert into copilote_voix_usage (mois, hd) values (p_mois, greatest(p_n, 0))
    on conflict (mois) do update set hd = copilote_voix_usage.hd + greatest(p_n, 0);
  end if;
end;
$$;
revoke all on function public.copilote_voix_compte(text, text, integer) from public, anon, authenticated;
grant execute on function public.copilote_voix_compte(text, text, integer) to service_role;
