-- Correctifs de l'audit (26/12/2026). Projet Supabase, schéma okapi.

-- 1) Sauvegardes : l'application envoie en « upsert », qui exige le droit UPDATE.
--    Aucune règle RLS UPDATE : une sauvegarde existante reste non modifiable.
grant update on okapi.sauvegardes to authenticated;

-- 2) Clé de signature de l'APK : lisible seulement par le serveur (fonction okapi-cle-signature).
create table okapi.cle_signature (
  id int primary key default 1 check (id = 1),
  keystore text not null,
  mot_de_passe text not null,
  cree_le timestamptz not null default now()
);
alter table okapi.cle_signature enable row level security;
revoke all on okapi.cle_signature from public, anon, authenticated;
grant select, insert on okapi.cle_signature to service_role;

-- 4) Chaque code d'accès désigne une seule personne.
alter table okapi.invitations add column proclamateur_id uuid references okapi.proclamateurs(id) on delete cascade;

drop function okapi.creer_invitation_roles(uuid, text[], integer, uuid);
create function okapi.creer_invitation_roles(p_assemblee uuid, p_roles text[], p_jours integer default 7,
  p_groupe uuid default null, p_proclamateur uuid default null)
returns text language plpgsql security definer set search_path = '' as $$
declare v_code text; v_alpha constant text := 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789'; i int; v_roles text[]; v_eff text;
begin
  if (select okapi.mon_role(p_assemblee)) is distinct from 'admin' then raise exception 'Réservé aux administrateurs'; end if;
  if p_proclamateur is null then
    raise exception 'Mettez à jour l''application : un code doit désigner une personne.'; end if;
  if not exists (select 1 from okapi.proclamateurs p where p.id = p_proclamateur and p.assemblee_id = p_assemblee
                 and p.deleted_at is null and p.statut = 'membre') then
    raise exception 'Personne introuvable dans la liste. Synchronisez puis réessayez.'; end if;
  v_roles := okapi.normaliser_roles(p_roles);
  v_eff := okapi.role_effectif(v_roles);
  if v_eff = 'surveillant' and p_groupe is null then raise exception 'Choisissez le groupe du surveillant'; end if;
  loop
    v_code := '';
    for i in 1..8 loop v_code := v_code || substr(v_alpha, 1 + floor(random() * length(v_alpha))::int, 1); end loop;
    exit when not exists (select 1 from okapi.invitations where code = v_code);
  end loop;
  insert into okapi.invitations (code, assemblee_id, role, roles, cree_par, expire_le, groupe_id, proclamateur_id)
    values (v_code, p_assemblee, v_eff, v_roles, auth.uid(), now() + make_interval(days => greatest(1, least(p_jours, 30))),
            case when v_eff = 'surveillant' then p_groupe end, p_proclamateur);
  return v_code;
end $$;
revoke all on function okapi.creer_invitation_roles(uuid, text[], integer, uuid, uuid) from public, anon;
grant execute on function okapi.creer_invitation_roles(uuid, text[], integer, uuid, uuid) to authenticated, service_role;

create or replace function okapi.verifier_acces(p_code text, p_nom text)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare v_inv okapi.invitations; v_tokens text[]; v_p okapi.proclamateurs;
begin
  select * into v_inv from okapi.invitations where code = upper(trim(p_code));
  if not found or v_inv.utilise_le is not null or v_inv.expire_le < now() or v_inv.proclamateur_id is null then
    raise exception 'Code invalide ou expiré';
  end if;
  v_tokens := array(select distinct w from unnest(string_to_array(okapi.norm_nom(p_nom), ' ')) w where w <> '');
  if coalesce(array_length(v_tokens, 1), 0) < 2 then
    raise exception 'Écrivez votre nom complet (prénom et nom).';
  end if;
  select p.* into v_p from okapi.proclamateurs p
    where p.id = v_inv.proclamateur_id and p.assemblee_id = v_inv.assemblee_id and p.deleted_at is null and p.statut = 'membre'
      and string_to_array(okapi.norm_nom(coalesce(p.prenom,'') || ' ' || coalesce(p.nom,'') || ' ' || coalesce(p.postnom,'')), ' ') @> v_tokens;
  if not found then
    raise exception 'Ce code est réservé à une autre personne, ou le nom est mal écrit.'; end if;
  if exists (select 1 from okapi.membres_app m join okapi.assemblees a on a.id = m.assemblee_id
             where m.proclamateur_id = v_p.id and a.cree_par = m.user_id) then
    raise exception 'Ce nom est celui du propriétaire de l''assemblée. Il se connecte autrement.';
  end if;
  return jsonb_build_object('proclamateur_id', v_p.id, 'assemblee_id', v_inv.assemblee_id, 'role', v_inv.role,
    'nom', trim(coalesce(v_p.prenom,'') || ' ' || coalesce(v_p.nom,'') || ' ' || coalesce(v_p.postnom,'')));
end $$;

-- L'ancienne voie (code sans nom) est fermée.
create or replace function okapi.utiliser_invitation(p_code text, p_nom_affiche text default null)
returns uuid language plpgsql security definer set search_path = '' as $$
begin
  raise exception 'Saisissez ce code sur l''écran de connexion, avec votre nom complet.';
end $$;
revoke execute on function okapi.creer_invitation(uuid, text, integer, uuid) from authenticated;

-- 3) Synchronisation : le schéma de l'application doit être exposé par l'API (sinon 406 « Invalid schema »).
--    Retour arrière : alter role authenticator reset pgrst.db_schemas;
alter role authenticator set pgrst.db_schemas = 'public, graphql_public, okapi';
notify pgrst, 'reload config';
notify pgrst, 'reload schema';
