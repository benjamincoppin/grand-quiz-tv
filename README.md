# Le Grand Quiz — Android TV

Jeu de quiz façon « jeu télé » : la TV affiche le plateau et le présentateur, les joueurs répondent avec leur téléphone (QR code).

## Installer le jeu sur une TV Android
Télécharge **LeGrandQuiz-TV.apk** dans l'onglet [Releases](../../releases/latest) et installe-le sur la TV (Android 7 ou plus).
Ensuite, l'appli vérifie elle-même à chaque lancement s'il existe une nouvelle version et propose de l'installer.

## Proposer une question (depuis chez soi)
1. Crée un compte GitHub gratuit si tu n'en as pas.
2. Clique sur **[Proposer une question](../../issues/new?template=question.yml)** et remplis le formulaire.
3. Quand la question est validée (étiquette `validée`), elle est ajoutée automatiquement au fichier de son thème et apparaît sur la TV au prochain lancement du jeu.

## Thèmes spéciaux
Un pack marqué « Thème spécial » (case à cocher dans l'éditeur de la TV) n'est jamais mélangé aux parties classiques.
L'animateur de la partie (le premier joueur connecté) peut le choisir dans « Mode de jeu » : toute la partie utilise alors uniquement ses questions.
Pour un thème spécial partagé via GitHub, ajoute `"special": true` à sa ligne dans `questions/packs.json`.

## Pour l'organisateur
- Les questions partagées sont dans le dossier `questions/` (un fichier CSV par thème, séparateur `;`). On peut aussi les modifier directement sur GitHub.
- Pour valider une proposition : ouvrir la proposition, vérifier la réponse, ajouter l'étiquette **validée**.
- L'éditeur de questions de la TV est accessible depuis un téléphone ou un PC : `http://<ip-de-la-tv>:8080/admin` (mot de passe par défaut : `quiz`).
- Chaque modification du code compile un nouvel APK (onglet Actions) et le publie dans Releases.

## Manches spéciales (fichiers de questions dédiés)

Chaque partie compte 5 manches, choisies par l'animateur ou tirées au hasard (la finale reste la dernière).
Cinq manches utilisent leurs propres fichiers, déclarés dans `questions/packs.json` avec un champ `"mode"` :

| Fichier | Mode | Format des colonnes |
|---|---|---|
| `choix_multiples.csv` | `multi` | 4 réponses ; colonne `bonne` = toutes les bonnes lettres (ex. `AC`) ; tout ou rien |
| `reponse_libre.csv` | `ecrit` | colonne A = réponse attendue ; B, C, D = variantes acceptées (facultatives) |
| `dans_l_ordre.csv` | `ordre` | A, B, C, D = les 4 éléments **dans le bon ordre** (ils sont mélangés à l'affichage) |
| `au_plus_proche.csv` | `proche` | A = nombre exact (point ou virgule) ; B = unité |
| `bombe.csv` | `bombe` | QCM classique, questions courtes |
