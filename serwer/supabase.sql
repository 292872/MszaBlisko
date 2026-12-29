-- Wklej w Supabase: SQL Editor -> New query -> Run.
-- Włącz też: Authentication -> Sign In / Providers -> Anonymous sign-ins.

create table public.mass_votes (
  user_id    uuid not null default auth.uid() references auth.users (id) on delete cascade,
  church_id  text not null check (church_id ~ '^[a-z0-9-]{1,30}$'),
  day_type   smallint not null check (day_type in (1, 2, 3)),   -- 1 pn-pt, 2 sobota, 3 niedziela
  mass_time  text not null check (mass_time ~ '^([01][0-9]|2[0-3]):[0-5][0-9]$'),
  vote       smallint not null check (vote in (-1, 1)),
  updated_at timestamptz not null default now(),
  primary key (user_id, church_id, day_type, mass_time)
);
create index mass_votes_church on public.mass_votes (church_id);
create index mass_votes_user on public.mass_votes (user_id, updated_at);

-- Każdy widzi i zmienia tylko własne głosy.
alter table public.mass_votes enable row level security;
revoke all on public.mass_votes from anon, authenticated;
grant select, insert, update on public.mass_votes to authenticated;
create policy own_select on public.mass_votes for select to authenticated using (user_id = (select auth.uid()));
create policy own_insert on public.mass_votes for insert to authenticated with check (user_id = (select auth.uid()));
create policy own_update on public.mass_votes for update to authenticated
  using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()));

-- Datę ustawia serwer. Limit: 60 różnych godzin na dobę od jednej osoby.
create function public.mass_votes_guard() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  new.updated_at := now();
  if (select count(*) from public.mass_votes v
      where v.user_id = new.user_id and v.updated_at > now() - interval '1 day') >= 60 then
    raise exception 'Za dużo głosów, spróbuj jutro';
  end if;
  return new;
end $$;
revoke execute on function public.mass_votes_guard() from public, anon, authenticated;
create trigger mass_votes_guard before insert or update on public.mass_votes
  for each row execute function public.mass_votes_guard();

-- Publiczne są tylko sumy, bez informacji kto głosował. Głosy starsze niż rok wygasają.
create function public.mass_totals(church_ids text[])
returns table (church_id text, day_type smallint, mass_time text, yes_votes bigint, no_votes bigint)
language sql stable security definer set search_path = '' as $$
  select v.church_id, v.day_type, v.mass_time,
         count(*) filter (where v.vote = 1), count(*) filter (where v.vote = -1)
  from public.mass_votes v
  where v.church_id = any (church_ids[1:200]) and v.updated_at > now() - interval '1 year'
  group by v.church_id, v.day_type, v.mass_time
$$;
revoke execute on function public.mass_totals(text[]) from public;
grant execute on function public.mass_totals(text[]) to anon, authenticated;
