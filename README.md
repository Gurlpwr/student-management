# Student Management

Application de gestion des étudiants, inscriptions et départements, réalisée avec
Spring Boot et MySQL. Le projet comprend une interface Angular de gestion des
départements, une chaîne CI/CD Jenkins, un déploiement Kubernetes sur Amazon EKS
et une configuration locale de monitoring Prometheus/Grafana.

> **Important — environnement de démonstration :** le déploiement EKS actuel
> utilise des NodePorts en HTTP, ouvre les ports `30080` et `30089` à toutes les
> adresses IPv4 et autorise un mot de passe MySQL vide. Ces choix facilitent
> la démonstration pédagogique, mais ne conviennent pas à la production.

## Sommaire

- [Architecture](#architecture)
- [Technologies](#technologies)
- [Fonctionnalités](#fonctionnalités)
- [Lancement local](#lancement-local)
- [Monitoring local](#monitoring-local)
- [Déploiement sur AWS EKS](#déploiement-sur-aws-eks)
- [Pipeline Jenkins](#pipeline-jenkins)
- [Difficultés rencontrées et solutions](#difficultés-rencontrées-et-solutions)
- [Plan de démonstration](#plan-de-démonstration)
- [Dépannage rapide](#dépannage-rapide)
- [Améliorations possibles](#améliorations-possibles)

## Architecture

```text
Navigateur
   |
   +-- Angular servi par Nginx (NodePort 30080)
   |      |
   |      +-- /student/* relayé par Nginx
   |                 |
   |                 +-- Service Kubernetes student-management-service:8089
   |                              |
   |                              +-- API Spring Boot (/student)
   |                                         |
   |                                         +-- mysql-service:3306
   |
   +-- Swagger (NodePort backend 30089)

Jenkins
   +-- Checkout -> tests Maven -> analyse SonarQube -> publication Nexus
   +-- build/push des images Docker -> déploiement sur EKS

Prometheus -> endpoint Actuator local -> Grafana
```

Les principaux manifests Kubernetes se trouvent dans `k8s/` :

| Fichier | Rôle |
| --- | --- |
| `k8s/mysql.yaml` | Déploiement MySQL et service interne `mysql-service`. |
| `k8s/deployment.yaml` | Déploiement du backend Spring Boot. |
| `k8s/service.yaml` | Service backend et NodePort `30089`. |
| `k8s/frontend.yaml` | Déploiement Angular/Nginx et NodePort `30080`. |
| `k8s/frontend-nginx-config.yaml` | Configuration Nginx stockée dans un ConfigMap Kubernetes. |
| `terraform/main.tf` | Cluster EKS, groupe de nœuds, rôles IAM référencés et règles réseau des NodePorts. |

### Flux d’une requête depuis l’interface

1. Angular appelle les routes commençant par `/student/Depatment`.
2. Nginx relaie la requête au service interne `student-management-service:8089`.
3. Spring Boot traite la route sous le contexte `/student` et accède à MySQL.
4. La réponse revient à Angular par le même proxy.

Le navigateur reste ainsi sur la même origine pour l’interface et ses appels API.
La règle Nginx de production retire l’en-tête `Origin` sur ces requêtes, ce qui
évite le rejet CORS rencontré avec l’adresse publique du frontend.

## Technologies

- **Backend :** Java 17, Spring Boot 3.5, Spring Web, Spring Data JPA,
  Hibernate, MySQL, Spring Actuator et Micrometer Prometheus.
- **Frontend :** Angular 20, TypeScript, formulaires réactifs et RxJS.
- **Tests :** JUnit, Spring Boot Test et H2 pour les tests concernés.
- **CI/CD et artefacts :** Jenkins, Maven, SonarQube, Nexus et Docker Hub.
- **Infrastructure :** Terraform, AWS EKS, EC2 et Kubernetes.
- **Monitoring local :** Prometheus et Grafana.

## Fonctionnalités

### Interface Département

L’interface Angular propose :

- l’affichage et la recherche de départements ;
- la création, la modification et la suppression ;
- la validation des champs requis et de leur longueur ;
- des états de chargement, de succès et des messages d’erreur API.

Un département comporte un identifiant, un nom, une localisation, un téléphone
et un responsable. Le chemin API historique est orthographié
`/Depatment` côté backend ; le frontend conserve volontairement ce chemin.

### API REST

Le contexte Spring Boot est `/student`, sur le port `8089`. Les routes
Département sont :

| Méthode | Route | Opération |
| --- | --- | --- |
| `GET` | `/student/Depatment/getAllDepartment` | Lister les départements |
| `GET` | `/student/Depatment/getDepartment/{id}` | Lire un département |
| `POST` | `/student/Depatment/createDepartment` | Créer un département |
| `PUT` | `/student/Depatment/updateDepartment` | Modifier un département |
| `DELETE` | `/student/Depatment/deleteDepartment/{id}` | Supprimer un département |

La documentation interactive est disponible sous
`/student/swagger-ui/index.html`. Les métriques Prometheus sont exposées par
`/student/actuator/prometheus`.

## Lancement local

### Prérequis

- Git ;
- JDK 17 ;
- Docker Desktop et Docker Compose ;
- Node.js 22 (utilisé par le Dockerfile frontend) et npm pour le lancement local Angular ;
- les dépendances Maven, installées automatiquement au premier build.

Les commandes ci-dessous sont données pour PowerShell, depuis la racine du dépôt.

### 1. Démarrer MySQL

Pour une première exécution, créez un conteneur MySQL local :

```powershell
docker run --name mysql-student `
  -p 3306:3306 `
  -e MYSQL_ALLOW_EMPTY_PASSWORD=yes `
  -e MYSQL_DATABASE=studentdb `
  -d mysql:8.0
```

Lors des exécutions suivantes, démarrez-le avec :

```powershell
docker start mysql-student
```

L’application locale est configurée dans
`src/main/resources/application.properties` pour accéder à
`jdbc:mysql://localhost:3306/studentdb` avec l’utilisateur `root` et un mot de
passe vide. Adaptez ces propriétés si votre installation MySQL est différente.

### 2. Démarrer le backend

Dans un terminal à la racine :

```powershell
.\mvnw.cmd spring-boot:run
```

Vérifiez que Spring Boot répond :

```text
http://localhost:8089/student/swagger-ui/index.html
```

### 3. Démarrer le frontend Angular

Dans un second terminal :

```powershell
Set-Location frontend
npm ci
npm start
```

Ouvrez `http://localhost:4200`. La configuration locale Angular appelle le
backend sur `localhost:8089`; le contrôleur autorise cette origine pour le
développement.

Pour compiler le frontend :

```powershell
npm run build
```

### 4. Exécuter les tests backend

Depuis la racine :

```powershell
.\mvnw.cmd test
```

Le pipeline Jenkins exécute actuellement les tests Département ciblés :

```powershell
.\mvnw.cmd clean test "-Dtest=DepartmentServiceTest,DepartmentServiceIntegrationTest"
```

## Monitoring local

La configuration de monitoring cible le backend lancé sur Windows, à
`host.docker.internal:8089`. Elle est détaillée dans
[`monitoring/README.md`](./monitoring/README.md).

1. Démarrer MySQL et Spring Boot comme indiqué ci-dessus.
2. Depuis la racine du dépôt, démarrer Prometheus et Grafana :

   ```powershell
   docker compose -f monitoring\docker-compose.yml up -d
   ```

3. Vérifier les endpoints :

   - métriques : `http://localhost:8089/student/actuator/prometheus`
   - cible Prometheus : `http://localhost:9090/targets`
   - Grafana : `http://localhost:3000`

Grafana utilise par défaut `admin` / `admin` en démonstration locale. Un mot de
passe peut être défini avant le démarrage :

```powershell
$env:GRAFANA_ADMIN_PASSWORD = "choisir-un-mot-de-passe"
docker compose -f monitoring\docker-compose.yml up -d
```

Arrêter les services sans supprimer leurs volumes de données :

```powershell
docker compose -f monitoring\docker-compose.yml down
```

## Déploiement sur AWS EKS

### Prérequis AWS

- un compte ou environnement de cours AWS autorisé à créer/utiliser EKS ;
- AWS CLI, Terraform et `kubectl` installés ;
- des identifiants AWS valides et non expirés ;
- les rôles IAM référencés par Terraform et autorisés dans le compte courant.

Les identifiants du Learner Lab sont temporaires. Ne les ajoutez jamais au
dépôt, au README, aux manifests Kubernetes ou à une capture d’écran.

### 1. Vérifier les identifiants et l’infrastructure

Connectez-vous avec les identifiants temporaires du compte AWS concerné, puis
vérifiez l’identité active :

```powershell
aws sts get-caller-identity
```

Depuis le dossier Terraform :

```powershell
Set-Location terraform
terraform init
terraform validate
terraform plan
```

Relisez le plan avant de l’appliquer. Si les changements correspondent à
l’infrastructure attendue :

```powershell
terraform apply
```

Le fichier référence un rôle de contrôle `LabRole` et un rôle EKS dédié aux
nœuds. Ces noms sont propres à l’environnement de cours utilisé lors du
développement. **Vérifiez leur existence et leur autorisation dans votre propre
compte avant d’exécuter Terraform** ; remplacez les références si votre compte
fournit d’autres rôles compatibles. Le groupe de nœuds est configuré pour
1 à 2 instances `t3.medium`.

### 2. Configurer `kubectl` et vérifier le cluster

```powershell
aws eks update-kubeconfig --name student-eks --region us-east-1
kubectl get nodes -o wide
kubectl get pods,services -o wide
```

Avant le déploiement applicatif, attendez que les nœuds soient `Ready`.

### 3. Déployer l’application

Le chemin recommandé est de lancer le pipeline Jenkins sur la branche
`departement`. Le pipeline construit et publie les images avec des tags
numérotés de build, puis applique les manifests Kubernetes.

Pour appliquer manuellement les manifests de base depuis la racine :

```powershell
kubectl apply -f k8s/mysql.yaml
kubectl apply -f k8s/service.yaml
kubectl apply -f k8s/frontend-nginx-config.yaml
kubectl apply -f k8s/frontend.yaml
kubectl apply -f k8s/deployment.yaml
kubectl get pods,services -o wide
```

Le manifeste backend contient l’image `hajerbgh/student-management:latest`.
Pour un déploiement reproductible, préférez l’image versionnée produite par
Jenkins plutôt que le tag mutable `latest`.

### 4. Accéder à l’application

Récupérez l’adresse publique d’un nœud EC2 du groupe EKS dans la console AWS,
puis utilisez :

```text
Interface : http://<IP-PUBLIQUE-DU-NŒUD>:30080
Swagger   : http://<IP-PUBLIQUE-DU-NŒUD>:30089/student/swagger-ui/index.html
```

L’adresse publique peut changer si les instances sont remplacées. Ne réutilisez
pas une IP d’une ancienne session sans la vérifier.

## Pipeline Jenkins

Le pipeline se trouve dans `Jenkinsfile`. Il s’exécute sur un agent Jenkins
disposant des commandes `sh`, Maven, Docker, AWS CLI et `kubectl`, ainsi que
d’un accès réseau à Jenkins, SonarQube et Nexus.

| Étape | Action |
| --- | --- |
| `Checkout Git` | Récupère la branche `departement`. |
| `Build & Tests (JUnit)` | Nettoie et exécute les tests Département ciblés avec Maven. |
| `SonarQube Analysis` | Publie l’analyse avec le credential Jenkins `sonar-token`. |
| `Deploy to Nexus` | Publie l’artefact Maven Snapshot. Utilise le credential `nexus-credentials`. |
| `Docker Build & Push` | Construit les images backend et frontend, puis pousse les tags du build et `latest` sur Docker Hub avec `dockerhub-creds`. |
| `Deploy to EKS` | Charge `aws-credentials`, actualise le kubeconfig, vérifie les nœuds, applique les manifests et attend les rollouts. |
| `post` | Affiche le résultat et envoie un courriel de succès ou d’échec. |

### Déclenchement automatique par GitHub

Le job Jenkins surveille la branche `departement` du dépôt
`https://github.com/Gurlpwr/student-management.git`. Son déclencheur GitHub est
activé ; un polling SCM toutes les cinq minutes sert également de solution de
secours.

Pour recevoir les événements `push`, Jenkins doit être accessible depuis
GitHub. En développement local, un tunnel ngrok peut exposer le port Jenkins ;
le webhook GitHub doit alors pointer vers
`https://<URL-PUBLIQUE-NGROK>/github-webhook/`, avec le type de contenu
`application/json` et l’événement **Just the push event**. Le tunnel ngrok doit
rester actif. Son URL peut changer à son redémarrage : mettre à jour le webhook
GitHub si nécessaire.

Un statut HTTP `200` dans ngrok confirme la réception de la requête, mais la
preuve que le pipeline a démarré est un nouveau build Jenkins marqué **Started
by GitHub push**. Vérifier également la branche et le commit affichés dans les
détails du build.

### Credentials Jenkins attendus

Créez les credentials suivants dans Jenkins, sans écrire leurs valeurs dans le
dépôt :

| ID Jenkins | Type attendu | Utilisation |
| --- | --- | --- |
| `sonar-token` | Secret text | Authentification SonarQube |
| `nexus-credentials` | Username with password | Publication Maven dans Nexus |
| `dockerhub-creds` | Username with password | Push des images sur Docker Hub |
| `aws-credentials` | Secret file au format AWS credentials | AWS CLI et accès EKS |

Le fichier AWS est fourni au pipeline comme `AWS_SHARED_CREDENTIALS_FILE`.
Renouvelez son contenu lorsqu’un jeton temporaire Learner Lab expire.

Les outils et services Jenkins doivent aussi être configurés pour correspondre
aux noms utilisés dans le Jenkinsfile : outil Maven `Maven3`, SonarQube à
`http://sonarqube:9000` et dépôt Nexus configuré à l’URL indiquée. Le Jenkinsfile
utilise les étapes Unix `sh` : l’agent d’exécution doit donc être compatible
avec ces étapes.

> **Interpréter correctement un build vert :** si le cluster ne contient aucun
> nœud `Ready`, le stage EKS s’arrête explicitement sans déployer. Le build peut
> donc se terminer avec succès pour les tests, l’analyse et la publication des
> images, alors que le déploiement applicatif a été ignoré. Vérifiez les logs de
> ce stage, les rollouts et les pods avant d’affirmer que la nouvelle version
> tourne sur EKS.

## Difficultés rencontrées et solutions

### 1. Environnement Docker Desktop / WSL

Docker Desktop et WSL ont présenté des problèmes de fonctionnement au début du
travail. La démarche retenue est de vérifier l’état de Docker Desktop, la
distribution WSL et les conteneurs/volumes concernés avant toute réinitialisation.
Une réinitialisation ou suppression de volumes peut effacer les données Jenkins
ou MySQL : sauvegarder les volumes nécessaires avant une opération destructive.

### 2. Connexion Jenkins

Le mot de passe initial indiqué par Jenkins n’était pas nécessairement le mot de
passe courant du compte après la fin de l’assistant de configuration. Le fichier
`initialAdminPassword` sert à l’installation initiale ; il ne permet pas de
retrouver automatiquement le mot de passe choisi ensuite. La récupération de
l’accès doit se faire sans supprimer le volume Jenkins ou ses jobs.

### 3. Nœuds EKS absents

Le cluster pouvait être actif alors que Kubernetes n’enregistrait aucun nœud.
L’investigation a distingué le rôle du plan de contrôle de celui des workers :
le rôle générique `LabRole` utilisé par les instances ne disposait pas des
autorisations attendues dans cet environnement (refus sur
`ec2:DescribeInstances`). Le nodegroup a été configuré avec le rôle dédié
`LabEksNodeRole`, qui possède les permissions EKS requises pour les nœuds. Après
recréation du nodegroup, les deux nœuds sont devenus `Ready`.

La leçon importante est de diagnostiquer le rôle et l’état du nodegroup avant de
recréer le cluster. Un changement des credentials Jenkins ne corrige pas à lui
seul un rôle IAM incorrect attaché aux workers.

### 4. Expiration des identifiants AWS

Les credentials temporaires du Learner Lab peuvent expirer pendant ou avant un
build. Une erreur `ExpiredToken` lors d’un appel AWS signifie qu’il faut
renouveler les credentials Jenkins, puis relancer le déploiement. Si l’échec
arrive après le push Docker, les images peuvent avoir été publiées sans que le
cluster ait été mis à jour.

### 5. Erreur HTTP 403 lors de la création d’un département

Le contrôleur autorisait l’origine `http://localhost:4200`, utilisée en
développement, mais pas l’origine publique du frontend Angular hébergé sur un
NodePort. L’API renvoyait `403 Invalid CORS request`.

La correction utilise Nginx comme proxy inverse : Angular envoie ses appels à
`/student/`, Nginx les relaie au service backend interne et supprime l’en-tête
`Origin`. La configuration a été rendue persistante via
`k8s/frontend-nginx-config.yaml`, montée dans le pod par `k8s/frontend.yaml` et
appliquée par Jenkins. Un POST valide a ensuite été vérifié à travers le
frontend ; le département de test a été supprimé immédiatement après.

### 6. Tests HTTP et corps JSON

Un premier test manuel de création renvoyait une erreur `400` parce que le
contenu JSON était mal transmis par PowerShell, et non parce que le proxy CORS
échouait. Le contrôle a consisté à envoyer un JSON valide, vérifier la réponse
de création, puis supprimer l’enregistrement temporaire.

## Plan de démonstration

Préparer la démonstration avant la séance : démarrer Jenkins et Grafana si une
démo locale est prévue, vérifier que les identifiants AWS ne sont pas expirés,
confirmer que les nœuds/pods sont actifs et tester les URLs depuis le réseau
utilisé pour la présentation.

### Déroulé suggéré (8 à 12 minutes)

1. **Présenter le besoin et l’architecture (1 min).**
   - Expliquer les trois couches : Angular, API Spring Boot et MySQL.
   - Montrer le chemin d’une requête, puis situer Jenkins, Docker et EKS.

2. **Montrer le pipeline Jenkins (2 min).**
   - Ouvrir le dernier build et expliquer checkout, tests, SonarQube, Nexus,
     build/push Docker et déploiement EKS.
   - Vérifier les logs du stage EKS : un résultat global `SUCCESS` ne suffit
     pas si le message indique que le déploiement a été ignoré faute de nœuds.

3. **Montrer l’état Kubernetes (1 min).**
   - Depuis un terminal configuré :

     ```powershell
     kubectl get nodes -o wide
     kubectl get pods,services -o wide
     ```

   - Expliquer que les workers doivent être `Ready` et les pods `Running`.

4. **Démontrer le CRUD Angular (2 à 3 min).**
   - Ouvrir `http://<IP-PUBLIQUE-DU-NŒUD>:30080`.
   - Créer un département de démonstration, vérifier son apparition dans la
     liste, modifier un champ, puis le supprimer si les données doivent rester
     propres.
   - Montrer la recherche et les messages de validation si le temps le permet.

5. **Relier l’interface à l’API (1 min).**
   - Ouvrir Swagger :
     `http://<IP-PUBLIQUE-DU-NŒUD>:30089/student/swagger-ui/index.html`.
   - Montrer la route Département et expliquer que Nginx relaie `/student/`
     vers le service Kubernetes backend.

6. **Présenter le monitoring (1 à 2 min, optionnel).**
   - Pour la démonstration locale, ouvrir Grafana sur `http://localhost:3000`.
   - Montrer le dashboard JVM Micrometer et l’endpoint Prometheus.
   - Préciser que le monitoring du dépôt cible le backend local sur le port 8089,
     pas automatiquement le backend EKS.

7. **Conclure (30 s).**
   - Résumer les apports : tests et analyse, images versionnées, déploiement
     Kubernetes, interface de gestion et diagnostic des incidents.
   - Mentionner que l’exposition HTTP/NodePort est réservée à cette démo.

### Vérifications juste avant la présentation

```powershell
kubectl get nodes
kubectl get pods
```

Ouvrir également l’interface et Swagger dans le navigateur, actualiser
l’interface avec `Ctrl+F5`, puis effectuer un test de création avec des données
de démonstration. Ne pas présenter une adresse IP ou un statut de build comme
actuel sans l’avoir vérifié le jour même.

## Dépannage rapide

| Symptôme | Vérifications |
| --- | --- |
| Frontend inaccessible | Vérifier l’IP publique actuelle, le NodePort `30080`, le pod frontend et la règle entrante AWS. |
| Swagger/API inaccessible | Vérifier le pod backend, le NodePort `30089`, le contexte `/student` et la règle entrante AWS. |
| `403 Invalid CORS request` | Vérifier le ConfigMap `student-management-frontend-nginx`, son montage et le rollout frontend. Tester via le frontend, pas avec une origine différente. |
| Pods `Pending` ou aucun nœud `Ready` | Vérifier le statut du nodegroup EKS, les instances EC2, leur rôle IAM, les quotas et les messages `kubectl describe`. |
| Jenkins `ExpiredToken` | Renouveler le fichier du credential `aws-credentials` puis relancer le stage de déploiement. |
| Build vert mais application ancienne | Vérifier si le déploiement EKS a été ignoré, le tag d’image appliqué et le résultat du rollout. |
| Backend inaccessible localement | Vérifier MySQL sur le port 3306, Spring Boot sur 8089 et les logs de l’application. |

Commandes de diagnostic utiles :

```powershell
kubectl describe pod <nom-du-pod>
kubectl logs deployment/student-management
kubectl rollout status deployment/student-management
kubectl rollout status deployment/student-management-frontend
```

## Améliorations possibles

- remplacer les NodePorts publics par un Ingress avec HTTPS et une politique
  réseau limitée ;
- stocker les mots de passe dans des Kubernetes Secrets ou un gestionnaire de
  secrets plutôt que dans les manifests ;
- activer un volume persistant pour les données MySQL et définir des sauvegardes ;
- gérer les valeurs d’environnement par variables Terraform et configurations
  spécifiques à chaque environnement ;
- faire échouer explicitement le pipeline si le déploiement est obligatoire
  mais que les nœuds ne sont pas prêts, ou distinguer clairement le résultat CI
  du résultat CD ;
- ajouter des tests d’intégration couvrant les différentes routes et un test
  automatisé de santé après déploiement ;
- ajouter des probes de disponibilité adaptées au backend et des alertes
  Prometheus.
