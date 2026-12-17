# Scolar-ID — Cartes scolaires et professionnelles

Application Android (Kotlin / Jetpack Compose) **100 % locale et hors-ligne d'abord** de gestion des établissements scolaires, création de cartes d'identité scolaires (élèves) et cartes professionnelles (enseignants & personnel) au format CR80.

Toutes les données (établissement, classes, élèves, enseignants, logo, signature et photos) sont stockées localement sur l'appareil (Room + fichiers internes) : **l'application fonctionne intégralement sans compte ni connexion**. Une synchronisation Google Drive **optionnelle** et une sauvegarde manuelle ZIP sont disponibles dans les **Paramètres**.

---

## 1. Sauvegarde manuelle (ZIP)

Depuis **Paramètres → Sauvegarde et restauration** :

1. **Exporter la sauvegarde** : crée une archive `ScolarID_<NomEcole>_YYYY-MM-DD.zip` contenant toutes vos données JSON, le logo, la signature et toutes les photos.
2. **Importer une sauvegarde** : affiche un aperçu du contenu puis propose **Remplacer toutes les données** (avec confirmation) ou **Fusionner (sans doublons)**.

---

## 2. Synchronisation Google Drive optionnelle (configuration minimale)

Depuis **Paramètres → Google Drive (optionnel)**, vous pouvez connecter un compte Google déjà présent sur le téléphone pour sauvegarder automatiquement en arrière-plan (dès qu'Internet est disponible) dans le dossier **`Cartes scolaires – NomEcole`** :
- **`Sauvegarde/`** : archive ZIP complète (écrasée à chaque mise à jour)
- **`Cartes/`** : PDF de cartes par classe
- **`Enseignants/`** : PDF des cartes professionnelles

> Aucun `GOOGLE_WEB_CLIENT_ID`, aucun serveur et aucun jeton d'identité ne sont nécessaires. Seul un identifiant **OAuth Android** est requis dans Google Cloud Console.

### Étapes dans Google Cloud Console

1. Ouvrez [Google Cloud Console](https://console.cloud.google.com/) et créez (ou sélectionnez) un projet.
2. **Activer l'API Google Drive** :
   - Menu **API et services → Bibliothèque**
   - Recherchez **Google Drive API** et cliquez sur **Activer**.
3. **Configurer l'écran de consentement OAuth (Google Auth Platform)** :
   - Allez dans **API et services → Écran de consentement OAuth** (ou **Google Auth Platform → Branding / Audience**).
   - Choisissez le type **Externe** et renseignez le nom de l'application (`ScolarID`) et votre adresse e-mail d'assistance.
   - Dans **Accès aux données / Champs d'application (Scopes)**, ajoutez uniquement :
     `https://www.googleapis.com/auth/drive.file`
   - Laissez l'application en mode **Test** et ajoutez votre adresse Gmail dans **Utilisateurs tests (Test users)**.
4. **Créer l'identifiant OAuth de type Android** :
   - Allez dans **API et services → Identifiants → + Créer des identifiants → ID client OAuth** (ou **Google Auth Platform → Clients → Create client**).
   - Type d'application : **Android**
   - Nom du paquet (*Package name*) : **`com.aistudio.scolarid.mkrtxv`**
   - Empreinte de certificat **SHA-1** : copiez la **SHA-1** de votre fichier `debug.keystore` (affichée dans le résumé du workflow GitHub **Build ScolarID Debug APK** ou **Générer la clé de signature**, ou via :
     ```bash
     keytool -list -v -keystore debug.keystore -storepass android -alias androiddebugkey
     ```
     ).
   - Cliquez sur **Créer** (aucun client Web n'est à créer).

---

## 3. Compiler l'APK et conserver `debug.keystore` via GitHub Actions

Le dépôt contient deux workflows :
- **`Build ScolarID Debug APK`** (`.github/workflows/build-apk.yml`) : compile automatiquement l'APK Debug à chaque `push` sur `main` ou manuellement (`workflow_dispatch`), et affiche la **SHA-1** utilisée dans le résumé de l'exécution. Aucun secret `GOOGLE_WEB_CLIENT_ID` n'est requis.
- **`Générer la clé de signature`** (`.github/workflows/generate-keystore.yml`) : crée un fichier `debug.keystore` fixe et affiche ses empreintes **SHA-1** et **SHA-256**.

### Fixer la clé `debug.keystore` (recommandé pour Google Drive et les mises à jour)

1. Exécutez **Générer la clé de signature** dans l'onglet **Actions** et téléchargez l'artefact **`ScolarID-debug-keystore`**.
2. Placez `debug.keystore` directement à la racine du dépôt (il n'est pas exclu par `.gitignore`), ou encodez-le en Base64 dans le secret GitHub **`DEBUG_KEYSTORE_BASE64`**.
3. Copiez la **SHA-1** affichée dans le résumé du workflow vers votre client OAuth **Android** dans Google Cloud Console.
4. Dans l'exécution du workflow **Build ScolarID Debug APK**, téléchargez l'artefact **`ScolarID-debug-apk`** puis installez l'APK sur votre téléphone.
