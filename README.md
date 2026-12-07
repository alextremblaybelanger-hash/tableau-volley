# Tableau Volley

Tableau de pointage pour les tournois de volleyball du secondaire : la tablette Android sert de panneau de contrôle, et la télé affiche le tableau.

## Installer sur la tablette

1. Sur la tablette, ouvrir le lien de la dernière version : `https://github.com/<compte>/tableau-volley/releases/latest/download/tableau-volley.apk`
2. Ouvrir le fichier téléchargé. Android demande d'autoriser l'installation depuis le navigateur : accepter.
3. Chaque nouvelle version s'installe par-dessus l'ancienne, avec le même lien.

## Compilation

GitHub compile l'app tout seul à chaque changement (voir `.github/workflows/build.yml`) et publie l'APK dans « Releases ». Aucun ordinateur n'est nécessaire.

## Contenu de la version 0.1

- Accueil, Match simple (noms et règles), écran Match complet
- Service automatique, maximum de points de suite au service, changement de côté à 8 au 3e set
- Temps d'arrêt, fin du set, fin du match, Annuler (jusqu'à revenir en attente)
- Sauvegarde à chaque point : si l'app se ferme, le match revient tel quel
- Aperçu du tableau télé (sombre ou clair) en plein écran sur la tablette
