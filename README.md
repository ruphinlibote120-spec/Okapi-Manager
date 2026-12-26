# Okapi Manager

Application Android de gestion des données des proclamateurs : fiches, rapports mensuels, résumé du mois.
Synchronisation en ligne entre plusieurs utilisateurs, avec fonctionnement hors connexion.

L'APK est compilé automatiquement à chaque modification (onglet Releases).

## Signature de l'APK
La clé n'est pas dans ce dépôt. La compilation de `main` la reçoit du serveur (fonction `okapi-cle-signature`,
identité vérifiée par jeton GitHub). La rotation (schéma v3) laisse la mise à jour s'installer par-dessus.
L'ancienne clé `android/okapi.keystore` ne sert plus qu'à Android 8.
