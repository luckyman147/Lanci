# LANCI

**De vrais projets pour les étudiants tunisiens, et des talents pour les entreprises locales.**

L'étudiant prouve qu'il est étudiant, construit son portfolio et postule à des missions payées. L'entreprise se fait
vérifier, publie des opportunités, discute avec les candidats et confirme le travail terminé. L'équipe examine les
identités et modère depuis un back-office. L'application est disponible en français, en anglais et en arabe (de droite
à gauche).

## La vidéo de promotion

<a href="docs/video/lanci-promo.mp4"><img src="docs/video/lanci-promo.webp" alt="Vidéo de promotion de LANCI" width="100%"></a>

**[▶ Regarder avec le son (MP4, 58 secondes)](docs/video/lanci-promo.mp4)**

## L'architecture en vidéo

![Vidéo de l'architecture de LANCI](docs/video/lanci-architecture.gif)

*La vidéo démarre toute seule et tourne en boucle (92 secondes, sans son).
[Version MP4](docs/video/lanci-architecture.mp4) pour la mettre en pause ou revenir en arrière.*

## La plateforme en un coup d'œil

![Architecture globale](docs/diagrams/01-overview.png)

## Les microservices

| Service | Technologie | Rôle | Données |
|---|---|---|---|
| **passerelle** | nginx | Unique point d'entrée : routage, limites de débit, court cache de la liste des opportunités, taille des envois, `X-Request-Id`, en-têtes de sécurité | aucune |
| **identity-service** | Java 21, Spring Boot 3.3 | Inscription, sessions, connexion en deux étapes, rôles et permissions, vérification des étudiants et des entreprises, notifications, photos de profil, journal d'audit, paramètres | base `identity_auth`, documents d'identité chiffrés |
| **marketplace-service** | Java 21, Spring Boot 3.3 | Pages entreprise, opportunités, candidatures, livraison et avis, chat, portfolio (projets, images, liens, CV), modération | base `marketplace`, fichiers du portfolio |
| **ai-service** | Python, FastAPI | Chat étudiant, briefs de projet, « Écrire avec l'IA », limites quotidiennes, cache des réponses | son propre volume |
| **notification-service** | Java 21, Spring Boot 3.3 | Transforme les messages en emails en fr / en / ar | aucune base |
| **platform-lib** | Bibliothèque Java | Format de réponse commun, erreurs, sécurité, événements et outbox, sûreté des images, traçage, enregistrement des services | — |

Dans chaque service Java, les couches sont `api → app → domain`, et `infra` implémente les ports. Des tests ArchUnit
font échouer la construction si une couche est contournée.

## Comment les services communiquent

Aucun service ne lit les tables d'un autre. Il existe trois façons de communiquer.

### 1. Des jetons signés

![Connexion et vérification des jetons](docs/diagrams/02-authentication.png)

identity-service émet un jeton d'accès RS256 de courte durée et un jeton de rafraîchissement tournant (cookie HttpOnly
sur le web). Les autres services vérifient eux-mêmes la signature avec les clés publiques de
`/.well-known/jwks.json` : une requête normale n'appelle pas identity-service. L'autorisation repose sur des
permissions et refuse par défaut.

### 2. Du HTTP interne, seulement quand la réponse est nécessaire tout de suite

Les routes `/api/v1/internal/*` ne sont pas exposées par la passerelle et exigent un jeton de service partagé.

| Appelant | Demande | Pour |
|---|---|---|
| marketplace, ai | identity : `students/{id}/status` | Cet étudiant est-il vérifié en ce moment ? |
| marketplace, ai | identity : `settings` | Paramètres de la plateforme (limites quotidiennes…) |
| notification | identity : `users/{id}/contact` | À qui envoyer l'email d'un événement |
| ai | marketplace : opportunités (API publique) | Répondre à partir de vraies annonces |

### 3. Des messages via RabbitMQ, pour tout ce qui peut attendre

![Messagerie](docs/diagrams/03-events.png)

Le changement et son message sont écrits dans la même transaction (**patron outbox**), puis relayés vers RabbitMQ avec
accusé de réception. Les envois en échec sont retentés, puis conservés dans une file d'échecs.

| Message | De | Vers | Effet |
|---|---|---|---|
| demande d'email (`lanci.email`) | identity | notification | Confirmation, mot de passe, invitation, résultat de vérification |
| `application.*`, `chat.message`, `job.*`, `opportunity.moderated` | marketplace | notification, identity | Email et notification dans l'application |
| `user.suspended`, `user.reactivated` | identity | marketplace | Masquer ou rétablir les opportunités d'une entreprise |
| `company.verification-decided` | identity | marketplace | Marquer l'entreprise vérifiée ou non |
| `audit.recorded` | marketplace | identity | Un seul journal pour les actions de l'équipe |

## Deux parcours à connaître

### La vérification d'un étudiant

![Vérification d'un étudiant](docs/diagrams/04-verification.png)

Les documents sont contrôlés (type, taille, netteté, avec antivirus ClamAV et lecture OCR en option), chiffrés par le
service avec une clé par fichier, puis seulement stockés. Un vérificateur décide dans le back-office. Les numéros
d'identité ne sont jamais stockés en clair.

### L'assistant IA

![Assistant IA](docs/diagrams/05-ai.png)

Le modèle est derrière une interface (`gemini`, `anthropic` ou un bouchon local `stub`). Ce que les gens écrivent est
traité comme une donnée et non comme une instruction, et chaque personne a une limite quotidienne de messages.

## Tous les écrans

Captures de l'application en local, avec des données de démonstration. Le back-office est en anglais. Cliquez sur une
image pour l'agrandir.

### Pages publiques et connexion

<table>
<tr>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/01-accueil.png"><img src="lanci-web/screenshots/01-accueil.png" alt="Accueil"></a><br><sub>Accueil</sub></td>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/02-opportunites.png"><img src="lanci-web/screenshots/02-opportunites.png" alt="Opportunités"></a><br><sub>Opportunités</sub></td>
</tr>
<tr>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/03-inscription.png"><img src="lanci-web/screenshots/03-inscription.png" alt="Inscription"></a><br><sub>Inscription</sub></td>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/04-connexion.png"><img src="lanci-web/screenshots/04-connexion.png" alt="Connexion"></a><br><sub>Connexion</sub></td>
</tr>
<tr>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/04b-connexion-deux-etapes.png"><img src="lanci-web/screenshots/04b-connexion-deux-etapes.png" alt="Vérification en deux étapes"></a><br><sub>Vérification en deux étapes</sub></td>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/05-mot-de-passe-oublie.png"><img src="lanci-web/screenshots/05-mot-de-passe-oublie.png" alt="Mot de passe oublié"></a><br><sub>Mot de passe oublié</sub></td>
</tr>
<tr>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/06-nouveau-mot-de-passe.png"><img src="lanci-web/screenshots/06-nouveau-mot-de-passe.png" alt="Nouveau mot de passe"></a><br><sub>Nouveau mot de passe</sub></td>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/07-verifiez-votre-boite.png"><img src="lanci-web/screenshots/07-verifiez-votre-boite.png" alt="Vérifiez votre boîte mail"></a><br><sub>Vérifiez votre boîte mail</sub></td>
</tr>
<tr>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/08-confirmation-email.png"><img src="lanci-web/screenshots/08-confirmation-email.png" alt="Confirmation de l'email"></a><br><sub>Confirmation de l'email</sub></td>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/09-introuvable.png"><img src="lanci-web/screenshots/09-introuvable.png" alt="Page introuvable"></a><br><sub>Page introuvable</sub></td>
</tr>
</table>

### Espace étudiant : compte et vérification

<table>
<tr>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/10-etudiant-reglages-profil.png"><img src="lanci-web/screenshots/10-etudiant-reglages-profil.png" alt="Réglages : profil"></a><br><sub>Réglages : profil</sub></td>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/10-etudiant-reglages-verification.png"><img src="lanci-web/screenshots/10-etudiant-reglages-verification.png" alt="Réglages : vérification"></a><br><sub>Réglages : vérification</sub></td>
</tr>
<tr>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/10-etudiant-reglages-notifications.png"><img src="lanci-web/screenshots/10-etudiant-reglages-notifications.png" alt="Réglages : notifications"></a><br><sub>Réglages : notifications</sub></td>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/10-etudiant-reglages-confidentialite.png"><img src="lanci-web/screenshots/10-etudiant-reglages-confidentialite.png" alt="Réglages : confidentialité"></a><br><sub>Réglages : confidentialité</sub></td>
</tr>
<tr>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/23-etudiant-non-verifie.png"><img src="lanci-web/screenshots/23-etudiant-non-verifie.png" alt="Pas encore vérifié"></a><br><sub>Pas encore vérifié</sub></td>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/14-etudiant-verification-informations.png"><img src="lanci-web/screenshots/14-etudiant-verification-informations.png" alt="Vérification : informations"></a><br><sub>Vérification : informations</sub></td>
</tr>
<tr>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/15-etudiant-verification-documents.png"><img src="lanci-web/screenshots/15-etudiant-verification-documents.png" alt="Vérification : documents"></a><br><sub>Vérification : documents</sub></td>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/15b-etudiant-documents-deposes.png"><img src="lanci-web/screenshots/15b-etudiant-documents-deposes.png" alt="Documents déposés"></a><br><sub>Documents déposés</sub></td>
</tr>
<tr>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/24-etudiant-dossier-en-attente.png"><img src="lanci-web/screenshots/24-etudiant-dossier-en-attente.png" alt="Dossier en attente"></a><br><sub>Dossier en attente</sub></td>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/11-etudiant-cloche.png"><img src="lanci-web/screenshots/11-etudiant-cloche.png" alt="Notifications"></a><br><sub>Notifications</sub></td>
</tr>
</table>

### Espace étudiant : missions

<table>
<tr>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/22-etudiant-opportunite.png"><img src="lanci-web/screenshots/22-etudiant-opportunite.png" alt="Détail d'une opportunité et candidature"></a><br><sub>Détail d'une opportunité et candidature</sub></td>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/18-etudiant-candidatures.png"><img src="lanci-web/screenshots/18-etudiant-candidatures.png" alt="Mes candidatures"></a><br><sub>Mes candidatures</sub></td>
</tr>
<tr>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/20-etudiant-messages.png"><img src="lanci-web/screenshots/20-etudiant-messages.png" alt="Messages"></a><br><sub>Messages</sub></td>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/21-etudiant-discussion.png"><img src="lanci-web/screenshots/21-etudiant-discussion.png" alt="Discussion et livraison"></a><br><sub>Discussion et livraison</sub></td>
</tr>
<tr>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/16-etudiant-portfolio.png"><img src="lanci-web/screenshots/16-etudiant-portfolio.png" alt="Mon portfolio"></a><br><sub>Mon portfolio</sub></td>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/17-etudiant-ajouter-projet.png"><img src="lanci-web/screenshots/17-etudiant-ajouter-projet.png" alt="Ajouter un projet"></a><br><sub>Ajouter un projet</sub></td>
</tr>
<tr>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/19-etudiant-assistant.png"><img src="lanci-web/screenshots/19-etudiant-assistant.png" alt="Assistant IA"></a><br><sub>Assistant IA</sub></td>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/12-etudiant-bulle-assistant.png"><img src="lanci-web/screenshots/12-etudiant-bulle-assistant.png" alt="Bulle de l'assistant"></a><br><sub>Bulle de l'assistant</sub></td>
</tr>
</table>

### Espace entreprise

<table>
<tr>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/30-entreprise-reglages.png"><img src="lanci-web/screenshots/30-entreprise-reglages.png" alt="Réglages du compte"></a><br><sub>Réglages du compte</sub></td>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/31-entreprise-profil.png"><img src="lanci-web/screenshots/31-entreprise-profil.png" alt="Mon entreprise"></a><br><sub>Mon entreprise</sub></td>
</tr>
<tr>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/32-entreprise-verification.png"><img src="lanci-web/screenshots/32-entreprise-verification.png" alt="Vérifier l'entreprise"></a><br><sub>Vérifier l'entreprise</sub></td>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/33-entreprise-mes-opportunites.png"><img src="lanci-web/screenshots/33-entreprise-mes-opportunites.png" alt="Mes opportunités"></a><br><sub>Mes opportunités</sub></td>
</tr>
<tr>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/34-entreprise-publier.png"><img src="lanci-web/screenshots/34-entreprise-publier.png" alt="Publier une opportunité"></a><br><sub>Publier une opportunité</sub></td>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/35-entreprise-modifier.png"><img src="lanci-web/screenshots/35-entreprise-modifier.png" alt="Modifier une opportunité"></a><br><sub>Modifier une opportunité</sub></td>
</tr>
<tr>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/36-entreprise-candidats.png"><img src="lanci-web/screenshots/36-entreprise-candidats.png" alt="Candidats"></a><br><sub>Candidats</sub></td>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/40-entreprise-portfolio-etudiant.png"><img src="lanci-web/screenshots/40-entreprise-portfolio-etudiant.png" alt="Portfolio d'un étudiant"></a><br><sub>Portfolio d'un étudiant</sub></td>
</tr>
<tr>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/38-entreprise-messages.png"><img src="lanci-web/screenshots/38-entreprise-messages.png" alt="Messages"></a><br><sub>Messages</sub></td>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/39-entreprise-discussion.png"><img src="lanci-web/screenshots/39-entreprise-discussion.png" alt="Discussion"></a><br><sub>Discussion</sub></td>
</tr>
<tr>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/37-entreprise-assistant.png"><img src="lanci-web/screenshots/37-entreprise-assistant.png" alt="Assistant IA"></a><br><sub>Assistant IA</sub></td>
</tr>
</table>

### Back-office de l'équipe

<table>
<tr>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/50-equipe-code-securite.png"><img src="lanci-web/screenshots/50-equipe-code-securite.png" alt="Code de sécurité de l'équipe"></a><br><sub>Code de sécurité de l'équipe</sub></td>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/51-admin-tableau-de-bord.png"><img src="lanci-web/screenshots/51-admin-tableau-de-bord.png" alt="Tableau de bord"></a><br><sub>Tableau de bord</sub></td>
</tr>
<tr>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/52-admin-utilisateurs.png"><img src="lanci-web/screenshots/52-admin-utilisateurs.png" alt="Utilisateurs"></a><br><sub>Utilisateurs</sub></td>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/53-admin-fiche-utilisateur.png"><img src="lanci-web/screenshots/53-admin-fiche-utilisateur.png" alt="Fiche utilisateur"></a><br><sub>Fiche utilisateur</sub></td>
</tr>
<tr>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/54-admin-signalements.png"><img src="lanci-web/screenshots/54-admin-signalements.png" alt="Signalements"></a><br><sub>Signalements</sub></td>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/55-admin-signalement.png"><img src="lanci-web/screenshots/55-admin-signalement.png" alt="Détail d'un signalement"></a><br><sub>Détail d'un signalement</sub></td>
</tr>
<tr>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/56-admin-suivi-ia.png"><img src="lanci-web/screenshots/56-admin-suivi-ia.png" alt="Suivi de l'IA"></a><br><sub>Suivi de l'IA</sub></td>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/57-admin-journal.png"><img src="lanci-web/screenshots/57-admin-journal.png" alt="Journal d'activité"></a><br><sub>Journal d'activité</sub></td>
</tr>
<tr>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/58-admin-parametres.png"><img src="lanci-web/screenshots/58-admin-parametres.png" alt="Paramètres"></a><br><sub>Paramètres</sub></td>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/60-verificateur-file.png"><img src="lanci-web/screenshots/60-verificateur-file.png" alt="File de vérification"></a><br><sub>File de vérification</sub></td>
</tr>
<tr>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/61-verificateur-dossier.png"><img src="lanci-web/screenshots/61-verificateur-dossier.png" alt="Dossier d'un étudiant"></a><br><sub>Dossier d'un étudiant</sub></td>
<td width="50%" valign="top" align="center"><a href="lanci-web/screenshots/62-verificateur-entreprises.png"><img src="lanci-web/screenshots/62-verificateur-entreprises.png" alt="Vérification des entreprises"></a><br><sub>Vérification des entreprises</sub></td>
</tr>
</table>

## Organisation du dépôt

```
lanci-backend/
  identity-service/      marketplace-service/    notification-service/
  ai-service/            platform-lib/
  deploy/                passerelle nginx et initialisation de la base
  docs/                  décisions d'architecture et notes (en anglais)
  docker-compose.yml
lanci-web/
  src/                   application web publique (sert aussi le back-office sous /admin)
  projects/backoffice/   back-office
  screenshots/           les captures ci-dessus
docs/
  diagrams/  video/      les schémas et la vidéo de cette page
```

## Lancer en local

Tout le backend (passerelle, 4 microservices, PostgreSQL, RabbitMQ, Consul, MailHog) démarre avec Docker Compose.
L'application web se lance à part.

### 0. Ce qu'il faut installer

- [Docker Desktop](https://www.docker.com/products/docker-desktop/), **démarré**
- Git
- [Node.js](https://nodejs.org/) 22 (ou 20.19 et plus) avec npm, pour l'application web

Java et Python ne sont pas nécessaires : les services sont construits dans Docker.

### 1. Récupérer le projet

```powershell
git clone https://github.com/luckyman147/Lanci.git
```

```powershell
cd Lanci/lanci-backend
```

### 2. Créer le fichier `.env`

Dans `lanci-backend`, créez un fichier nommé `.env`. Une seule ligne est obligatoire :

```
IDENTITY_DB_PASSWORD=choisissez-un-mot-de-passe-local
```

Les trois réglages suivants sont facultatifs. Ajoutez-les dans le même fichier. Ce fichier est ignoré par Git : **n'y
mettez jamais de secret ailleurs**.

### 3. Initialiser la clé API Gemini (assistant IA)

> **⚠️ Sans clé Gemini, l'assistant IA ne donne pas de vraies réponses** : il utilise un bouchon local de test.

Créez une clé sur [Google AI Studio](https://aistudio.google.com/apikey), puis ajoutez à `.env` :

```
AI_PROVIDER=gemini
AI_PROVIDER_API_KEY=votre-clé-ici
AI_MODEL=gemini-3.5-flash-lite
```

Indiquez bien `AI_MODEL` : le modèle par défaut, `gemini-2.5-flash`, n'est plus ouvert aux nouvelles clés.

### 4. Initialiser Cloudinary (stockage des fichiers)

Sans Cloudinary, les fichiers restent dans des volumes Docker sur votre machine : rien à faire.

1. Créez un compte sur [Cloudinary](https://cloudinary.com/users/register_free).
2. Dans la console Cloudinary, ouvrez les clés API (**API Keys**) et notez le *cloud name*, l'*API key* et
   l'*API secret*.
3. Ajoutez à `.env` :

```
CLOUDINARY_URL=cloudinary://API_KEY:API_SECRET@CLOUD_NAME
LANCI_VERIFICATION_STORAGE=cloudinary
LANCI_MARKETPLACE_STORAGE=cloudinary
```

4. Si les services tournent déjà, rechargez les deux qui l'utilisent :

```powershell
docker compose up -d identity-service marketplace-service
```

| Service | Ce qu'il envoie | Dossier Cloudinary | Accès |
|---|---|---|---|
| identity-service | documents d'identité, **chiffrés avant l'envoi** | `lanci/dev/identity/` | privé |
| marketplace-service | CV (PDF) | `lanci/dev/cv/` | privé |
| marketplace-service | images du portfolio | `lanci/dev/portfolio/` | adresse publique chez Cloudinary |

Les fichiers déjà enregistrés en local ne sont pas copiés vers Cloudinary. Cette configuration Docker chiffre les
documents avec des **clés de développement publiques** : n'envoyez pas de vraies cartes d'identité.

### 5. Envoyer de vrais emails (facultatif)

Par défaut, les emails arrivent dans MailHog (http://localhost:8025). Pour les envoyer avec Gmail, créez un
[mot de passe d'application](https://myaccount.google.com/apppasswords), puis ajoutez à `.env` :

```
SMTP_HOST=smtp.gmail.com
SMTP_PORT=587
SMTP_AUTH=true
SMTP_STARTTLS=true
SMTP_USER=votre-adresse@gmail.com
SMTP_PASSWORD=mot-de-passe-d-application
MAIL_FROM=votre-adresse@gmail.com
```

### 6. Démarrer le serveur et tous les microservices

Depuis `lanci-backend` :

```powershell
docker compose up -d --build
```

Le premier démarrage télécharge et compile tout : comptez plusieurs minutes. Vérifiez ensuite que les conteneurs sont
démarrés (`healthy` pour les services) :

```powershell
docker compose ps
```

La passerelle répond sur http://localhost:8080/healthz avec `ok`. Consul (http://localhost:8500) montre les services
enregistrés.

### 7. Ouvrir chaque microservice

En temps normal, **seule la passerelle est ouverte** : l'application passe par http://localhost:8080. Pour ouvrir aussi
chaque service directement sur votre machine, ajoutez le fichier `docker-compose.ports.yml` :

```powershell
docker compose -f docker-compose.yml -f docker-compose.ports.yml up -d
```

| Microservice | État de santé | Documentation de l'API |
|---|---|---|
| identity-service | http://localhost:8081/actuator/health | http://localhost:8081/swagger-ui/index.html |
| marketplace-service | http://localhost:8083/actuator/health | — |
| ai-service | http://localhost:8084/healthz | http://localhost:8084/docs |
| notification-service | http://localhost:8085/actuator/health | — (il n'a pas d'API) |

Travailler sur un seul service (remplacez `identity-service` par le nom voulu) :

```powershell
docker compose logs -f identity-service
```

```powershell
docker compose restart identity-service
```

Après une modification du code de ce service :

```powershell
docker compose up -d --build identity-service
```

`restart` ne relit pas le fichier `.env` : après un changement de réglage, utilisez `docker compose up -d`.

### 8. Démarrer l'application web

Dans un **deuxième terminal**, depuis le dossier `Lanci/lanci-web`, dirigez le serveur de développement vers la
passerelle puis démarrez-le :

```powershell
$env:LANCI_API = "http://localhost:8080"; $env:LANCI_MARKET_API = $env:LANCI_API; $env:LANCI_AI_API = $env:LANCI_API
```

```powershell
npm install
```

```powershell
npm start
```

Ouvrez http://localhost:4200. Pour vous connecter, créez un compte, puis confirmez l'email depuis MailHog (ou votre
boîte mail si vous avez configuré Gmail).

| Adresse | Contenu |
|---|---|
| http://localhost:4200 | Application web |
| http://localhost:8080 | Passerelle de l'API |
| http://localhost:8025 | MailHog, la boîte mail de développement |
| http://localhost:15672 | Administration de RabbitMQ (`lanci` / `lanci-dev`) |
| http://localhost:8500 | Consul |

### 9. Arrêter

```powershell
docker compose down
```

Les données sont gardées. `docker compose down -v` les **efface** (base de données et fichiers).

### En cas de problème

| Message ou symptôme | Solution |
|---|---|
| `set IDENTITY_DB_PASSWORD in .env` | Le fichier `.env` manque dans `lanci-backend` |
| `port is already allocated` | Un autre programme utilise le port (souvent 8080 ou 5432) : arrêtez-le |
| `Pool overlaps with other one on this address space` | Un autre réseau Docker utilise `10.250.0.0/24` (souvent une autre copie du projet) : faites `docker compose down` dans cette copie |
| `502` juste après le démarrage | Les services Java démarrent encore : attendez une minute |
| `password authentication failed` | Le mot de passe a changé après le premier démarrage : `docker compose down -v` (efface les données) |
| L'IA répond un texte de test | Vérifiez les trois lignes Gemini, puis `docker compose up -d ai-service` |

> **Développement local uniquement.** Le fichier compose utilise le profil `dev` : des comptes pré-créés avec un mot
> de passe connu, et des jetons et clés par défaut publics dans ce dépôt. N'exposez jamais cette installation sur un
> réseau. Un vrai déploiement demande le profil de production, ses propres secrets et TLS.

## Tests

```powershell
cd lanci-backend; mvn -B verify
```

```powershell
cd lanci-backend/ai-service; pip install -r requirements-dev.txt; python -m pytest -q
```

```powershell
cd lanci-web; npm test
```

Les tests d'intégration Java utilisent Testcontainers : Docker doit être démarré.
