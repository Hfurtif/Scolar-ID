# Scolar-ID — Cartes scolaires et professionnelles

Application Android (Kotlin / Jetpack Compose) de gestion des établissements scolaires, création de cartes d'identité scolaires (élèves) et cartes professionnelles (enseignants & personnel) au format CR80 avec synchronisation hors-ligne vers Google Drive (`drive.file`).

---

## Compiler et télécharger l'APK via GitHub Actions

Le dépôt inclut le workflow `.github/workflows/build-apk.yml` qui compile automatiquement l'APK Debug à chaque `push` sur `main` ou lors d'un lancement manuel.

### 1. Créer le secret `GOOGLE_WEB_CLIENT_ID` dans GitHub

1. Ouvrez votre dépôt sur **GitHub**.
2. Allez dans **Settings** (Paramètres) → **Secrets and variables** → **Actions**.
3. Cliquez sur **New repository secret**.
4. Renseignez :
   - **Name** : `GOOGLE_WEB_CLIENT_ID`
   - **Secret** : votre identifiant client OAuth 2.0 de type **Application Web** créé dans Google Cloud Console (ex. `1234567890-abcdef.apps.googleusercontent.com`).
5. Cliquez sur **Add secret**.

> **Note Google Cloud Console :** pensez également à ajouter l'empreinte **SHA-1** de votre certificat de signature dans l'identifiant OAuth de type **Android** (nom du package : `com.aistudio.scolarid.mkrtxv`) et à activer l'**API Google Drive**.

### 2. Lancer le build et télécharger l'APK

1. Ouvrez l'onglet **Actions** de votre dépôt GitHub.
2. Sélectionnez le workflow **Build ScolarID Debug APK** dans la colonne de gauche.
3. Un build démarre automatiquement après chaque `push` sur `main`, ou vous pouvez cliquer sur **Run workflow** → **Run workflow** pour le déclencher manuellement.
4. Une fois le workflow terminé avec succès (coche verte), cliquez sur l'exécution correspondante.
5. Descendez jusqu'à la section **Artifacts** en bas de la page et cliquez sur **`ScolarID-debug-apk`** pour télécharger l'archive `.zip` contenant le fichier `.apk`.
6. Décompressez l'archive et installez l'APK sur votre téléphone Android.
