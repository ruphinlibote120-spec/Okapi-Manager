-- Rubrique « Nominations » : historique des nominations et postes sans autre emplacement (schéma okapi).
create table okapi.nominations (
  id uuid primary key,
  assemblee_id uuid not null references okapi.assemblees(id) on delete cascade,
  poste text not null check (poste in ('ancien','assistant_ministeriel','pionnier_permanent','coordinateur','secretaire',
    'surveillant_service','surveillant_groupe','adjoint_groupe','prepose','detenteur','suppleant','auditeur')),
  proclamateur_id uuid not null references okapi.proclamateurs(id) on delete cascade,
  groupe_id uuid references okapi.groupes(id) on delete cascade,
  debut date,
  fin date,
  note text not null default '',
  updated_at timestamptz not null default now(),
  updated_by uuid,
  deleted_at timestamptz
);
create index nominations_sync on okapi.nominations (assemblee_id, updated_at);
create index nominations_personne on okapi.nominations (proclamateur_id);
create index nominations_groupe on okapi.nominations (groupe_id);

alter table okapi.nominations enable row level security;
revoke all on okapi.nominations from anon, authenticated;
grant select, insert, update on okapi.nominations to authenticated;
grant all on okapi.nominations to service_role;

-- Lecture : administrateur et secrétaire ; le lecteur sauf les postes des comptes ; les responsables des comptes pour ceux-ci.
create policy nominations_lire on okapi.nominations for select to authenticated using (
  (select okapi.mon_role(assemblee_id)) in ('admin','secretaire')
  or (poste not in ('secretaire','prepose','detenteur','suppleant','auditeur') and (select okapi.mon_role(assemblee_id)) = 'lecteur')
  or (poste in ('secretaire','prepose','detenteur','suppleant','auditeur') and (select okapi.acces_comptes(assemblee_id))));
create policy nominations_ajouter on okapi.nominations for insert to authenticated with check (
  (select okapi.mon_role(assemblee_id)) in ('admin','secretaire')
  and exists (select 1 from okapi.proclamateurs p where p.id = proclamateur_id and p.assemblee_id = nominations.assemblee_id));
create policy nominations_modifier on okapi.nominations for update to authenticated
  using ((select okapi.mon_role(assemblee_id)) in ('admin','secretaire'))
  with check ((select okapi.mon_role(assemblee_id)) in ('admin','secretaire'));

create trigger t_touch before insert or update on okapi.nominations for each row execute function okapi.touch();

-- Journal des modifications : la même fonction, avec une ligne pour les nominations.
do $maj$
declare def text := pg_get_functiondef('okapi.log_change()'::regprocedure);
  repere constant text := $r$elsif TG_TABLE_NAME = 'groupes' then$r$;
begin
  if position(repere in def) = 0 then raise exception 'log_change a changé : repère introuvable'; end if;
  execute replace(def, repere, $n$elsif TG_TABLE_NAME = 'nominations' then
    select trim(coalesce(prenom,'') || ' ' || coalesce(nom,'')) into pn from okapi.proclamateurs where id = (r->>'proclamateur_id')::uuid;
    res := 'Nomination · ' || coalesce(pn,'?') || ' · ' || replace(r->>'poste', '_', ' ') || case when r->>'fin' is null then '' else ' (terminée)' end;
  $n$ || repere);
end $maj$;
create trigger trg_log after insert or update on okapi.nominations for each row execute function okapi.log_change();

notify pgrst, 'reload schema';
