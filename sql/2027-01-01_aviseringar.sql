-- Aviseringar till adminappen på Android. Lägger bara till, inget befintligt tas bort.
-- Appen frågar avisering_hamta med en egen slumpad token. Den ger bara antal, aldrig alias eller profiltext.
-- Går något fel ångras allt av sig självt (begin/commit).
begin;

-- Vilka steg i tratten som betyder "spelade till slutet", och hur det ska sägas. Tomt = ingen avisering.
alter table spel_private.trattsteg add column avisering text;
update spel_private.trattsteg set avisering = 'spelat en hel resa i Språngskiktet'      where spel = 'ua'       and steg = 'rapport';
update spel_private.trattsteg set avisering = 'spelat Brickan på Grand till slutet'     where spel = 'salt'     and steg = 'tidning';
update spel_private.trattsteg set avisering = 'spelat klart ett spel i Paraguay 1864'   where spel = 'pm'       and steg = 'klar_1';
update spel_private.trattsteg set avisering = 'fått sin profil i Baksätes-Express'      where spel = 'baksates' and steg = 'resultat';

create table spel_private.avisering_enheter (
  token_hash bytea primary key,
  skapad timestamptz not null default now(),
  senast timestamptz not null default now()
);
alter table spel_private.avisering_enheter enable row level security;
revoke all on spel_private.avisering_enheter from public, anon, authenticated, service_role;

-- Slå på: kräver Master Admin-nyckeln. Högst fem telefoner, och de som varit tysta i 60 dagar glöms.
create function public.admin_avisering_pa(p_secret text, p_token text)
returns json language plpgsql security definer set search_path to '' as $function$
declare
  e text := spel_private.admin_ok(p_secret);
begin
  if e is not null then return json_build_object('ok', false, 'error', e); end if;
  if p_token is null or p_token !~ '^[0-9a-f]{64}$' then
    return json_build_object('ok', false, 'error', 'token');
  end if;
  delete from spel_private.avisering_enheter where senast < now() - interval '60 days';
  insert into spel_private.avisering_enheter (token_hash) values (sha256(convert_to(p_token, 'UTF8')))
    on conflict (token_hash) do update set senast = now();
  delete from spel_private.avisering_enheter where token_hash not in
    (select token_hash from spel_private.avisering_enheter order by senast desc, skapad desc limit 5);
  return json_build_object('ok', true);
end $function$;

-- Slå av: räcker att ha sin egen token.
create function public.avisering_av(p_token text)
returns json language plpgsql security definer set search_path to '' as $function$
begin
  delete from spel_private.avisering_enheter where token_hash = sha256(convert_to(coalesce(p_token, ''), 'UTF8'));
  return json_build_object('ok', true);
end $function$;

-- Vad som har hänt sedan p_sedan. Spelens statistik har bara datum, så där skickas antal per dag och appen jämför själv.
create function public.avisering_hamta(p_token text, p_sedan timestamptz default null)
returns json language plpgsql security definer set search_path to '' as $function$
declare
  v_nu timestamptz := now() - interval '10 seconds';   -- marginal för det som håller på att sparas
  v_sedan timestamptz := greatest(coalesce(p_sedan, now()), now() - interval '30 days');
begin
  update spel_private.avisering_enheter set senast = now()
    where token_hash = sha256(convert_to(coalesce(p_token, ''), 'UTF8'));
  if not found then return json_build_object('ok', false, 'error', 'token'); end if;
  return json_build_object(
    'ok', true,
    'nu', v_nu,
    'medlemmar', (select count(*) from auth.users where email like '%@pilot.flen' and created_at > v_sedan and created_at <= v_nu),
    'profiler', (select count(*) from public.profiler where profil_text is not null and created_at > v_sedan and created_at <= v_nu),
    'spel', coalesce((
      select json_agg(json_build_object('dag', x.skapad, 'spel', x.spel, 'n', x.n, 'vad', x.avisering))
      from (
        select s.skapad, s.spel, t.avisering, count(*) n
        from spel_private.steg s join spel_private.trattsteg t on t.spel = s.spel and t.steg = s.steg
        where t.avisering is not null and s.skapad >= (now() at time zone 'Europe/Stockholm')::date - 6
        group by 1, 2, 3
      ) x), '[]'::json)
  );
end $function$;

-- Alla konton i Relationspiloten, även de som inte har någon profil än (de saknas i admin_oversikt).
create function public.admin_registrerade(p_secret text)
returns json language plpgsql security definer set search_path to '' as $function$
declare
  e text := spel_private.admin_ok(p_secret);
begin
  if e is not null then return json_build_object('ok', false, 'error', e); end if;
  return json_build_object(
    'ok', true,
    'antal', (select count(*) from auth.users where email like '%@pilot.flen'),
    'utan_profil', coalesce((
      select json_agg(json_build_object('alias', x.alias, 'dag', x.dag, 'pausad', x.pausad) order by x.created_at desc)
      from (
        select split_part(u.email, '@', 1) alias, (u.created_at at time zone 'Europe/Stockholm')::date dag, u.created_at,
               exists (select 1 from public.pausade_aventyr a where a.user_id = u.id) pausad
        from auth.users u
        where u.email like '%@pilot.flen' and not exists (select 1 from public.profiler p where p.user_id = u.id)
        order by u.created_at desc limit 500
      ) x), '[]'::json)
  );
end $function$;

revoke all on function public.admin_avisering_pa(text, text), public.avisering_av(text),
  public.avisering_hamta(text, timestamptz), public.admin_registrerade(text) from public, authenticated, service_role;
grant execute on function public.admin_avisering_pa(text, text), public.avisering_av(text),
  public.avisering_hamta(text, timestamptz), public.admin_registrerade(text) to anon;

commit;
