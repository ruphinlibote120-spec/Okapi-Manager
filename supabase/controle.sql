-- Contrôle des modifications : tout changement fait par un autre que le propriétaire est gardé
-- avec l'avant et l'après, pour que le propriétaire l'accepte, le corrige ou le refuse.

create table if not exists okapi.controle (
  id bigint generated always as identity primary key,
  assemblee_id uuid not null references okapi.assemblees(id) on delete cascade,
  table_name text not null,
  cle text not null,                 -- id de la ligne (code pour une invitation)
  action text not null,              -- ajouté, modifié, supprimé, rétabli
  resume text not null default '',
  auteur uuid,
  auteur_nom text not null default '',
  avant jsonb,                       -- champs changés ; vide pour un ajout
  apres jsonb,                       -- vide pour une suppression définitive
  contexte jsonb not null default '{}'::jsonb, -- pour réunir les écritures d'une même nomination
  statut text not null default 'en_attente' check (statut in ('en_attente','accepte','corrige','refuse')),
  created_at timestamptz not null default now(),
  decide_le timestamptz
);
create index if not exists controle_attente on okapi.controle (assemblee_id, statut, id desc);
alter table okapi.controle enable row level security;
revoke all on okapi.controle from anon, authenticated;
grant select on okapi.controle to authenticated;
drop policy if exists controle_lecture on okapi.controle;
create policy controle_lecture on okapi.controle for select to authenticated
  using ((select okapi.est_proprietaire(assemblee_id)));

create or replace function okapi.controle_resume(t text, r jsonb) returns text
language plpgsql stable security definer set search_path = '' as $$
declare pn text;
begin
  if r->>'proclamateur_id' is not null then
    select trim(coalesce(prenom,'') || ' ' || coalesce(nom,'')) into pn
      from okapi.proclamateurs where id = (r->>'proclamateur_id')::uuid;
  end if;
  return case t
    when 'proclamateurs' then 'Fiche · ' || trim(coalesce(r->>'prenom','') || ' ' || coalesce(r->>'nom','') || ' ' || coalesce(r->>'postnom',''))
    when 'rapports' then 'Rapport ' || to_char((r->>'mois')::date, 'MM/YYYY') || ' · ' || coalesce(pn,'?')
    when 'presences' then 'Assistance du ' || to_char((r->>'date_reunion')::date, 'DD/MM/YYYY')
    when 'reunions' then 'Réunions ' || to_char((r->>'mois')::date, 'MM/YYYY')
    when 'visites' then 'Visite du ' || to_char((r->>'date_visite')::date, 'DD/MM/YYYY')
    when 'groupes' then 'Groupe · ' || coalesce(r->>'nom','')
    when 'semaines_particulieres' then 'Semaine particulière du ' || to_char((r->>'semaine')::date, 'DD/MM/YYYY')
    when 'comptes' then 'Comptes · ' || coalesce(r->>'type','') || ' du ' || to_char((r->>'date_ref')::date, 'DD/MM/YYYY')
    when 'comptes_pieces' then 'Comptes · pièce jointe du ' || to_char((r->>'date_ref')::date, 'DD/MM/YYYY')
    when 'membres_app' then 'Accès de ' || coalesce(r->>'nom_affiche', pn, '?')
    when 'invitations' then 'Code d''accès pour ' || coalesce(pn,'?')
    when 'assemblees' then 'Informations de l''assemblée'
    when 'nominations' then 'Nomination · ' || coalesce(pn,'?') || ' · ' || replace(coalesce(r->>'poste',''), '_', ' ')
    else t end;
end $$;

create or replace function okapi.controler() returns trigger
language plpgsql security definer set search_path = '' as $$
declare o jsonb; n jsonb; r jsonb; av jsonb; ap jsonb; act text; a uuid; v_nom text;
begin
  if auth.uid() is null or coalesce(current_setting('okapi.sans_controle', true), '') = '1' then return null; end if;
  begin
    if TG_OP <> 'INSERT' then o := to_jsonb(old); end if;
    if TG_OP <> 'DELETE' then n := to_jsonb(new); end if;
    r := coalesce(n, o);
    a := (case when TG_TABLE_NAME = 'assemblees' then r->>'id' else r->>'assemblee_id' end)::uuid;
    if okapi.est_proprietaire(a) then return null; end if;

    if TG_OP = 'INSERT' then
      if n->>'deleted_at' is not null then return null; end if;
      act := 'ajouté';
      -- un ajout n'a pas besoin des fichiers pour être annulé : on ne les recopie pas
      select jsonb_object_agg(key, case when length(value::text) > 2000 then to_jsonb('(fichier)'::text) else value end)
        into ap from jsonb_each(n);
    elsif TG_OP = 'DELETE' then
      act := 'supprimé'; av := o;
    else
      select jsonb_object_agg(key, o->key), jsonb_object_agg(key, value) into av, ap
        from jsonb_each(n) where key not in ('updated_at','updated_by') and (o->key) is distinct from value;
      if ap is null then return null; end if;
      act := case
        when o->>'deleted_at' is null and n->>'deleted_at' is not null then 'supprimé'
        when o->>'deleted_at' is not null and n->>'deleted_at' is null then 'rétabli'
        else 'modifié' end;
    end if;

    select nom_affiche into v_nom from okapi.membres_app where user_id = auth.uid() and assemblee_id = a limit 1;
    insert into okapi.controle (assemblee_id, table_name, cle, action, resume, auteur, auteur_nom, avant, apres, contexte)
      values (a, TG_TABLE_NAME, case when TG_TABLE_NAME = 'invitations' then r->>'code' else r->>'id' end,
              act, coalesce(okapi.controle_resume(TG_TABLE_NAME, r), TG_TABLE_NAME), auth.uid(),
              coalesce(nullif(v_nom, ''), auth.jwt() ->> 'email', ''), av, ap,
              jsonb_strip_nulls(jsonb_build_object('poste', r->>'poste', 'proclamateur_id', r->>'proclamateur_id',
                'groupe_id', r->>'groupe_id', 'type', r->>'type')));
  exception when others then
    -- le contrôle ne doit jamais empêcher un enregistrement
    raise warning 'controle : %', sqlerrm;
  end;
  return null;
end $$;

create or replace function okapi.decider_controle(p_id bigint, p_decision text, p_forcer boolean default false)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare c okapi.controle; cur jsonb; col text; cols text; rechange jsonb;
begin
  select * into c from okapi.controle where id = p_id for update;
  if not found then raise exception 'Modification introuvable'; end if;
  if not okapi.est_proprietaire(c.assemblee_id) then raise exception 'Réservé au propriétaire'; end if;
  if c.statut <> 'en_attente' then return jsonb_build_object('ok', true); end if;
  if p_decision in ('accepte', 'corrige') then
    update okapi.controle set statut = p_decision, decide_le = now() where id = p_id;
    return jsonb_build_object('ok', true);
  end if;
  if p_decision is distinct from 'refuse' then raise exception 'Décision inconnue'; end if;

  col := case when c.table_name = 'invitations' then 'code' else 'id' end;
  perform set_config('okapi.sans_controle', '1', true);
  execute format('select to_jsonb(x) from okapi.%I x where x.%I::text = $1 for update', c.table_name, col)
    into cur using c.cle;

  if c.avant is null then                       -- ajout : on le retire
    if cur is not null then
      if c.table_name = 'invitations' then
        delete from okapi.membres_app m where m.assemblee_id = c.assemblee_id
          and m.user_id = (cur->>'utilise_par')::uuid
          and m.user_id <> (select cree_par from okapi.assemblees where id = c.assemblee_id);
        delete from okapi.invitations where code = c.cle;
      elsif cur ? 'deleted_at' then
        execute format('update okapi.%I set deleted_at = now() where id::text = $1 and deleted_at is null', c.table_name)
          using c.cle;
      else
        execute format('delete from okapi.%I where %I::text = $1', c.table_name, col) using c.cle;
      end if;
    end if;
    update okapi.controle set statut = 'refuse', decide_le = now()
      where assemblee_id = c.assemblee_id and table_name = c.table_name and cle = c.cle and statut = 'en_attente';
  elsif c.apres is null then                    -- suppression définitive : on remet la ligne
    if cur is null then
      execute format('insert into okapi.%I select * from jsonb_populate_record(null::okapi.%I, $1) on conflict do nothing',
                     c.table_name, c.table_name) using c.avant;
    end if;
  else                                          -- modification : on remet les anciennes valeurs
    if cur is null then raise exception 'Cet élément n''existe plus'; end if;
    select jsonb_agg(key) into rechange from jsonb_each(c.apres)
      where (cur->key) is distinct from value and (cur->key) is distinct from (c.avant->key);
    if rechange is not null and not p_forcer then
      return jsonb_build_object('ok', false, 'rechange', rechange);
    end if;
    select string_agg(format('%I = r.%I', key, key), ', ') into cols from jsonb_each(c.avant);
    execute format('update okapi.%I x set %s from jsonb_populate_record(null::okapi.%I, $1) r where x.%I::text = $2',
                   c.table_name, cols, c.table_name, col) using c.avant, c.cle;
    execute format('select to_jsonb(x) from okapi.%I x where x.%I::text = $1', c.table_name, col)
      into cur using c.cle;
    if exists (select 1 from jsonb_each(c.avant) where (cur->key) is distinct from value) then
      raise exception 'Refus impossible : ce mois de comptes est clos. Rouvrez-le, puis refusez.';
    end if;
  end if;
  perform set_config('okapi.sans_controle', '', true);
  update okapi.controle set statut = 'refuse', decide_le = now() where id = p_id;
  return jsonb_build_object('ok', true);
end $$;

-- Plusieurs écritures d'une même action (une nomination) : tout ou rien, de la plus récente à la plus ancienne.
create or replace function okapi.decider_controles(p_ids bigint[], p_decision text, p_forcer boolean default false)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare i bigint; r jsonb; stop jsonb;
begin
  begin
    for i in select x from unnest(p_ids) x order by x desc loop
      r := okapi.decider_controle(i, p_decision, p_forcer);
      if not (r->>'ok')::boolean then stop := r; raise exception using errcode = 'P0100'; end if;
    end loop;
  exception when sqlstate 'P0100' then
    perform set_config('okapi.sans_controle', '', true);
    return stop;
  end;
  return jsonb_build_object('ok', true);
end $$;

create or replace function okapi.accepter_controles(p_ids bigint[]) returns integer
language plpgsql security definer set search_path = '' as $$
declare n integer;
begin
  update okapi.controle set statut = 'accepte', decide_le = now()
    where id = any(p_ids) and statut = 'en_attente' and okapi.est_proprietaire(assemblee_id);
  get diagnostics n = row_count;
  return n;
end $$;

revoke execute on function okapi.decider_controle(bigint, text, boolean), okapi.accepter_controles(bigint[]),
  okapi.decider_controles(bigint[], text, boolean), okapi.controle_resume(text, jsonb), okapi.controler() from public, anon;
grant execute on function okapi.decider_controle(bigint, text, boolean), okapi.decider_controles(bigint[], text, boolean),
  okapi.accepter_controles(bigint[]) to authenticated;

do $$
declare t text;
begin
  foreach t in array array['proclamateurs','rapports','presences','reunions','visites','groupes',
      'semaines_particulieres','comptes','comptes_pieces','membres_app','invitations','assemblees','nominations'] loop
    if to_regclass('okapi.' || t) is not null then
      execute format('drop trigger if exists trg_z_controle on okapi.%I', t);
      execute format('create trigger trg_z_controle after insert or update or delete on okapi.%I for each row execute function okapi.controler()', t);
    end if;
  end loop;
end $$;

notify pgrst, 'reload schema';
