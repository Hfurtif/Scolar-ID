# Scolar-ID — Cartes scolaires et professionnelles

Application Android (Kotlin / Jetpack Compose) de gestion des établissements scolaires, création de cartes d'identité scolaires (élèves) et cartes professionnelles (enseignants & personnel) au format CR80 avec synchronisation hors-ligne vers Google Drive (`drive.file`).

---

## Compiler et télécharger l'APK via GitHub Actions

Le dépôt inclut deux workflows GitHub Actions :
- **`Générer la clé de signature`** (`.github/workflows/generate-keystore.yml`) : génère une clé de signature persistante `debug.keystore` et affiche ses empreintes **SHA-1** et **SHA-256**.
- **`Build ScolarID Debug APK`** (`.github/workflows/build-apk.yml`) : compile automatiquement l'APK Debug à chaque `push` sur `main` ou lors d'un lancement manuel.

---

### 1. Générer la clé de signature (`debug.keystore`) et récupérer le SHA-1 / SHA-256

> Faire cette étape **une seule fois** permet à toutes vos compilations GitHub Actions d'utiliser la même signature APK et garantit que la connexion Google Sign-In fonctionne durablement.

1. Ouvrez l'onglet **Actions** de votre dépôt GitHub.
2. Sélectionnez le workflow **Générer la clé de signature** dans la colonne de gauche.
3. Cliquez sur **Run workflow** → **Run workflow**.
4. Une fois l'exécution terminée, cliquez dessus pour ouvrir le résumé :
   - Les empreintes **SHA-1** et **SHA-256** s'affichent directement dans le résumé de l'exécution.
   - Copiez l'empreinte **SHA-1** (et si besoin **SHA-256**) pour votre identifiant client OAuth 2.0 **Android** dans Google Cloud Console (nom du package : `com.aistudio.scolarid.mkrtxv`).
5. Descendez dans la section **Artifacts**, téléchargez **`ScolarID-debug-keystore`**, puis décompressez l'archive pour obtenir le fichier `debug.keystore`.
6. Ajoutez et validez (`commit` + `push`) ce fichier `debug.keystore` à la **racine du dépôt GitHub** (`.gitignore` autorise désormais son suivi).
   - Lors des prochains builds, le workflow `Build ScolarID Debug APK` détectera et utilisera automatiquement ce `debug.keystore`.

---

### 2. Créer le secret `GOOGLE_WEB_CLIENT_ID` dans GitHub

1. Ouvrez votre dépôt sur **GitHub**.
2. Allez dans **Settings** (Paramètres) → **Secrets and variables** → **Actions**.
3. Cliquez sur **New repository secret**.
4. Renseignez :
   - **Name** : `GOOGLE_WEB_CLIENT_ID`
   - **Secret** : votre identifiant client OAuth 2.0 de type **Application Web** créé dans Google Cloud Console (ex. `1234567890-abcdef.apps.googleusercontent.com`).
5. Cliquez sur **Add secret**.

> **Note Google Cloud Console :** pensez également à activer l'**API Google Drive** et à ajouter l'empreinte **SHA-1** récupérée à l'étape 1 dans votre identifiant OAuth **Android**.

---

### 3. Lancer le build et télécharger l'APK

1. Ouvrez l'onglet **Actions** de votre dépôt GitHub.
2. Sélectionnez le workflow **Build ScolarID Debug APK** dans la colonne de gauche.
3. Un build démarre automatiquement après chaque `push` sur `main`, ou vous pouvez cliquer sur **Run workflow** → **Run workflow** pour le déclencher manuellement.
4. Une fois le workflow terminé avec succès (coche verte), cliquez sur l'exécution correspondante.
5. Descendez jusqu'à la section **Artifacts** en bas de la page et cliquez sur **`ScolarID-debug-apk`** pour télécharger l'archive `.zip` contenant le fichier `.apk`.
6. Décompressez l'archive et installez l'APK sur votre téléphone Android.
