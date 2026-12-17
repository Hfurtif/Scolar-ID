# Scolar-ID — Cartes scolaires et professionnelles

Application Android (Kotlin / Jetpack Compose) de gestion des établissements scolaires, création de cartes d'identité scolaires (élèves) et cartes professionnelles (enseignants & personnel) au format CR80 avec synchronisation hors-ligne vers Google Drive (`drive.file`).

---

## Compiler et télécharger l'APK via GitHub Actions

Le dépôt inclut deux workflows GitHub Actions :
- **`Générer la clé de signature`** (`.github/workflows/generate-keystore.yml`) : génère une clé de signature `debug.keystore` et affiche ses empreintes **SHA-1** et **SHA-256**.
- **`Build ScolarID Debug APK`** (`.github/workflows/build-apk.yml`) : compile automatiquement l'APK Debug à chaque `push` sur `main` ou lors d'un lancement manuel, et affiche l'empreinte **SHA-1** utilisée dans le résumé de l'exécution.

---

### 1. Fixer la clé de signature (`DEBUG_KEYSTORE_BASE64`) pour conserver la même SHA-1

À défaut de clé fixe, le workflow génère une clé temporaire à chaque build et la **SHA-1 change à chaque fois**, ce qui fait échouer la connexion Google Sign-In.

#### Option A — Depuis un téléphone (recommandé si vous n'avez pas d'ordinateur)
1. Ouvrez votre dépôt sur **GitHub** → onglet **Actions** → workflow **Générer la clé de signature** → **Run workflow**.
2. À la fin du workflow, ouvrez l'exécution, notez la **SHA-1** affichée dans le résumé, puis téléchargez l'artefact **`ScolarID-debug-keystore`** et décompressez le `.zip` pour récupérer `debug.keystore`.
3. Convertissez `debug.keystore` en une seule ligne Base64 :
   - Avec **Termux** sur Android :
     ```bash
     base64 -w0 ~/storage/downloads/debug.keystore
     ```
   - Ou depuis une application Android de conversion Base64 (importez le fichier `debug.keystore` et copiez la chaîne Base64 générée, sans retours à la ligne).
4. Créez le secret sur GitHub :
   - Allez dans **Settings** (Paramètres) → **Secrets and variables** → **Actions** → **New repository secret**.
   - **Name** : `DEBUG_KEYSTORE_BASE64`
   - **Secret** : collez le texte Base64 complet de `debug.keystore`.
   - Cliquez sur **Add secret**.

#### Option B — En ligne de commande (Linux / macOS / Git Bash)
```bash
base64 -w0 debug.keystore
```
*(Sur macOS : `base64 -i debug.keystore | tr -d '\n'`)*

Copiez la chaîne affichée et enregistrez-la dans le secret GitHub **`DEBUG_KEYSTORE_BASE64`** (ou placez directement le fichier `debug.keystore` à la racine du dépôt).

---

### 2. Créer le secret `GOOGLE_WEB_CLIENT_ID` dans GitHub

1. Ouvrez votre dépôt sur **GitHub**.
2. Allez dans **Settings** (Paramètres) → **Secrets and variables** → **Actions**.
3. Cliquez sur **New repository secret**.
4. Renseignez :
   - **Name** : `GOOGLE_WEB_CLIENT_ID`
   - **Secret** : votre identifiant client OAuth 2.0 de type **Application Web** créé dans Google Cloud Console (ex. `1234567890-abcdef.apps.googleusercontent.com`).
5. Cliquez sur **Add secret**.

> Tant que ce secret n'est pas configuré, le workflow compile l'APK avec un avertissement, mais la connexion Google ne fonctionnera pas dans l'application.

---

### 3. Copier l'empreinte SHA-1 dans Google Cloud Console

1. Après exécution de **`Build ScolarID Debug APK`** (ou **`Générer la clé de signature`**), ouvrez l'exécution dans l'onglet **Actions** et copiez la valeur **SHA-1** affichée dans le résumé (**Summary**).
2. Ouvrez [Google Cloud Console](https://console.cloud.google.com/) → **API et services** → **Identifiants**.
3. Ouvrez (ou créez) votre **ID client OAuth 2.0** de type **Android** :
   - **Nom du package** : `com.aistudio.scolarid.mkrtxv`
   - **Empreinte du certificat SHA-1** : collez la **SHA-1** copiée depuis le résumé GitHub Actions.
4. Enregistrez les modifications et vérifiez que l'**API Google Drive** est bien activée dans **Bibliothèque**.

---

### 4. Lancer le build et télécharger l'APK

1. Ouvrez l'onglet **Actions** de votre dépôt GitHub.
2. Sélectionnez le workflow **Build ScolarID Debug APK** dans la colonne de gauche.
3. Un build démarre automatiquement après chaque `push` sur `main`, ou vous pouvez cliquer sur **Run workflow** → **Run workflow** pour le déclencher manuellement.
4. Une fois le workflow terminé avec succès (coche verte), ouvrez l'exécution.
5. Descendez jusqu'à la section **Artifacts** et cliquez sur **`ScolarID-debug-apk`** pour télécharger l'archive `.zip` contenant le fichier `.apk`.
6. Décompressez l'archive et installez l'APK sur votre téléphone Android.
