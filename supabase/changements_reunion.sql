-- Changements de réunion : deux motifs de plus, l'autre assemblée et le sort de chaque réunion.
-- jour_semaine / jour_weekend : '' (ancienne version), 'inchange', 'annulee' ou la nouvelle date.
alter table okapi.semaines_particulieres
  add column if not exists autre_assemblee text not null default '',
  add column if not exists jour_semaine text not null default '',
  add column if not exists jour_weekend text not null default '';
alter table okapi.semaines_particulieres drop constraint if exists semaines_particulieres_motif_check;
alter table okapi.semaines_particulieres add constraint semaines_particulieres_motif_check
  check (motif in ('memorial', 'assemblee_regionale', 'assemblee_circonscription', 'semaine_speciale', 'semaine_speciale_autre'));
alter table okapi.semaines_particulieres drop constraint if exists semaines_particulieres_jours_check;
alter table okapi.semaines_particulieres add constraint semaines_particulieres_jours_check
  check (jour_semaine ~ '^(|inchange|annulee|\d{4}-\d{2}-\d{2})$' and jour_weekend ~ '^(|inchange|annulee|\d{4}-\d{2}-\d{2})$');
