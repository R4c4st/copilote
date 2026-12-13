-- migration recopiée depuis la base (appliquée le 24/11/2026), versionnée le 13/12/2026
create extension if not exists pg_net;
create extension if not exists pg_cron;
select cron.schedule('tempo-dispatch', '* * * * *', $cmd$
select net.http_post(
  url := 'https://pvafdjygxnvjwohjjhal.supabase.co/functions/v1/tempo-push',
  headers := jsonb_build_object('content-type','application/json','Authorization','Bearer <<SECRET_RETIRE>>'),
  body := jsonb_build_object('action','dispatch','secret',(select v from public.tempo_config where k='cron_secret')),
  timeout_milliseconds := 20000
) where exists (select 1 from public.tempo_reminders where sent = false and fire_at <= now());
$cmd$);
