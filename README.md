# Scolar-ID — Cartes scolaires et professionnelles

Application Android (Kotlin / Jetpack Compose) **100 % locale et hors-ligne** de gestion des établissements scolaires, création de cartes d'identité scolaires (élèves) et cartes professionnelles (enseignants & personnel) au format CR80.

Toutes les données (établissement, classes, élèves, enseignants, logo, signature et photos) restent stockées uniquement sur l'appareil, sans compte ni synchronisation cloud.

---

## Sauvegarde et restauration manuelle (ZIP)

Depuis **Paramètres → Sauvegarde et restauration** :

1. **Exporter la sauvegarde** :
   - Appuyez sur **Exporter la sauvegarde** pour enregistrer un fichier unique nommé `ScolarID_<NomEcole>_YYYY-MM-DD.zip` via le sélecteur de fichiers Android (dans vos Téléchargements, carte SD, clé USB ou votre propre service de stockage).
   - Ce fichier ZIP contient toutes vos données (école, classes, élèves, enseignants) ainsi que le logo, la signature et toutes les photos.
   - Un rappel automatique s'affiche si aucune sauvegarde n'a encore été faite ou si la dernière date de plus de 7 jours.
2. **Importer une sauvegarde** :
   - Appuyez sur **Importer une sauvegarde** (ou **Restaurer depuis une sauvegarde ZIP** lors de la première configuration) et sélectionnez votre archive `.zip`.
   - L'application affiche d'abord un résumé du contenu (nom de l'école, nombre de classes, élèves, enseignants, photos et date), puis vous propose :
     - **Remplacer toutes les données** *(avec confirmation)* : efface les données actuelles de l'appareil et restaure intégralement la sauvegarde.
     - **Fusionner (sans doublons)** : ajoute uniquement les nouvelles classes, nouveaux élèves et nouveaux enseignants sans créer de doublons sur le matricule.

---

## Compiler et télécharger l'APK via GitHub Actions

Le dépôt inclut deux workflows GitHub Actions :
- **`Build ScolarID Debug APK`** (`.github/workflows/build-apk.yml`) : compile automatiquement l'APK Debug à chaque `push` sur `main` ou lors d'un lancement manuel (`workflow_dispatch`). Aucun secret Google ou clé API n'est nécessaire.
- **`Générer la clé de signature`** (`.github/workflows/generate-keystore.yml`) : génère une clé de signature `debug.keystore` fixe si vous souhaitez mettre à jour l'APK sans désinstaller l'application.

### 1. Lancer le build et télécharger l'APK

1. Ouvrez l'onglet **Actions** de votre dépôt GitHub.
2. Sélectionnez le workflow **Build ScolarID Debug APK** dans la colonne de gauche.
3. Un build démarre automatiquement après chaque `push` sur `main`, ou cliquez sur **Run workflow** → **Run workflow** pour le déclencher manuellement.
4. Une fois le workflow terminé avec succès (coche verte), ouvrez l'exécution.
5. Descendez jusqu'à la section **Artifacts** et cliquez sur **`ScolarID-debug-apk`** pour télécharger l'archive `.zip` contenant le fichier `.apk`.
6. Décompressez l'archive et installez l'APK sur votre téléphone Android.

### 2. (Optionnel) Fixer la clé de signature (`DEBUG_KEYSTORE_BASE64`) pour les mises à jour

Pour pouvoir installer une nouvelle version par-dessus l'ancienne sans perte de données :

1. Exécutez le workflow **Générer la clé de signature** dans l'onglet **Actions** → téléchargez l'artefact **`ScolarID-debug-keystore`** et récupérez `debug.keystore`.
2. Soit placez directement `debug.keystore` à la racine du dépôt, soit encodez-le en Base64 (`base64 -w0 debug.keystore`) et enregistrez la chaîne obtenue dans GitHub → **Settings** → **Secrets and variables** → **Actions** → **New repository secret** sous le nom **`DEBUG_KEYSTORE_BASE64`**.
