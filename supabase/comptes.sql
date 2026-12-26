-- Comptabilité de l'assemblée : écritures, mois, audits et réglages (schéma okapi).
create table okapi.comptes (
  id uuid primary key,
  assemblee_id uuid not null references okapi.assemblees(id) on delete cascade,
  type text not null check (type in ('operation','mois','audit','reglages')),
  date_ref date not null,
  donnees jsonb not null default '{}'::jsonb,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  deleted_at timestamptz
);
create index comptes_sync on okapi.comptes (assemblee_id, updated_at);

create table okapi.comptes_historique (
  id bigint generated always as identity primary key,
  compte_id uuid not null,
  assemblee_id uuid not null references okapi.assemblees(id) on delete cascade,
  ancien jsonb,
  nouveau jsonb not null,
  user_id uuid,
  created_at timestamptz not null default now()
);
create index comptes_historique_ass on okapi.comptes_historique (assemblee_id, created_at desc);

-- Accès : administrateur, secrétaire, et les responsables des comptes nommés dans les réglages.
create function okapi.acces_comptes(a uuid) returns boolean
language sql stable security definer set search_path = '' as $$
  select exists (
    select 1 from okapi.membres_app m where m.assemblee_id = a and m.user_id = (select auth.uid())
      and (m.role in ('admin','secretaire') or exists (
        select 1 from okapi.comptes c where c.assemblee_id = a and c.type = 'reglages' and c.deleted_at is null
          and m.proclamateur_id::text in (c.donnees->>'prepose', c.donnees->>'detenteur', c.donnees->>'suppleant')))
  )
$$;

alter table okapi.comptes enable row level security;
alter table okapi.comptes_historique enable row level security;
revoke all on okapi.comptes, okapi.comptes_historique from anon, authenticated;
grant select, insert, update on okapi.comptes to authenticated;
grant select on okapi.comptes_historique to authenticated;
grant all on okapi.comptes, okapi.comptes_historique to service_role;

create policy comptes_lire on okapi.comptes for select to authenticated
  using ((select okapi.acces_comptes(assemblee_id)));
create policy comptes_ajouter on okapi.comptes for insert to authenticated
  with check ((select okapi.acces_comptes(assemblee_id))
    and (type in ('operation','mois') or (select okapi.mon_role(assemblee_id)) in ('admin','secretaire')));
create policy comptes_modifier on okapi.comptes for update to authenticated
  using ((select okapi.acces_comptes(assemblee_id))
    and (type in ('operation','mois') or (select okapi.mon_role(assemblee_id)) in ('admin','secretaire')))
  with check ((select okapi.acces_comptes(assemblee_id))
    and (type in ('operation','mois') or (select okapi.mon_role(assemblee_id)) in ('admin','secretaire')));
create policy comptes_historique_lire on okapi.comptes_historique for select to authenticated
  using ((select okapi.acces_comptes(assemblee_id)));

-- Un mois clôturé ne change plus : toute modification reprend l'ancienne version.
create function okapi.comptes_proteger() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  if old.type in ('operation','mois') and exists (
    select 1 from okapi.comptes c where c.assemblee_id = old.assemblee_id and c.type = 'mois'
      and c.date_ref = date_trunc('month', old.date_ref)::date and c.donnees->>'clos' = 'true') then
    return old;
  end if;
  return new;
end $$;

create function okapi.comptes_archiver() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  if TG_OP = 'UPDATE' and old.donnees = new.donnees and old.date_ref = new.date_ref
     and old.deleted_at is not distinct from new.deleted_at then return new; end if;
  insert into okapi.comptes_historique (compte_id, assemblee_id, ancien, nouveau, user_id)
    values (new.id, new.assemblee_id, case when TG_OP = 'UPDATE' then to_jsonb(old) end, to_jsonb(new), auth.uid());
  return new;
end $$;

revoke execute on function okapi.comptes_proteger(), okapi.comptes_archiver() from public, anon, authenticated;
revoke execute on function okapi.acces_comptes(uuid) from public, anon;
grant execute on function okapi.acces_comptes(uuid) to authenticated;

create trigger a_proteger before update on okapi.comptes for each row execute function okapi.comptes_proteger();
create trigger t_touch before insert or update on okapi.comptes for each row execute function okapi.touch();
create trigger z_archiver after insert or update on okapi.comptes for each row execute function okapi.comptes_archiver();

-- Pièces jointes (photos des accusés de réception, factures) : table à part pour ne pas alourdir les écritures.
create table okapi.comptes_pieces (
  id uuid primary key,
  assemblee_id uuid not null references okapi.assemblees(id) on delete cascade,
  date_ref date not null,
  donnees jsonb not null default '{}'::jsonb,
  updated_at timestamptz not null default now(),
  updated_by uuid,
  deleted_at timestamptz
);
create index comptes_pieces_sync on okapi.comptes_pieces (assemblee_id, updated_at);
alter table okapi.comptes_pieces enable row level security;
revoke all on okapi.comptes_pieces from anon, authenticated;
grant select, insert, update on okapi.comptes_pieces to authenticated;
grant all on okapi.comptes_pieces to service_role;
create policy comptes_pieces_lire on okapi.comptes_pieces for select to authenticated using ((select okapi.acces_comptes(assemblee_id)));
create policy comptes_pieces_ajouter on okapi.comptes_pieces for insert to authenticated with check ((select okapi.acces_comptes(assemblee_id)));
create policy comptes_pieces_modifier on okapi.comptes_pieces for update to authenticated using ((select okapi.acces_comptes(assemblee_id))) with check ((select okapi.acces_comptes(assemblee_id)));
create trigger t_touch before insert or update on okapi.comptes_pieces for each row execute function okapi.touch();
