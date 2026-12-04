# Guide DevOps — Student Management

Ce guide décrit l'architecture locale, le pipeline Jenkins, la conteneurisation Docker et le déploiement AWS du projet `student-management` (branche `feature/student-management`, module `Student`).

---

## 1. Prérequis & Services locaux

### Démarrer la base MySQL
```powershell
docker start student-mysql
docker exec student-mysql mysqladmin ping -h localhost -u root
```

### Démarrer la stack DevOps (Jenkins, SonarQube, PostgreSQL, Nexus)
```powershell
docker compose up -d
```

Interfaces locales :
- **Jenkins** : http://localhost:8080 (utilisateur `admin`)
- **SonarQube** : http://localhost:9000
- **Nexus** : http://localhost:8081 (utilisateur `admin`)
- **MySQL** : `localhost:3306`, base `studentdb`

> **Note mémoire (PC 8 Go RAM)** : `docker-compose.yml` limite la mémoire JVM de Jenkins (`512m`), SonarQube (`384m` par processus) et Nexus (`512m`) pour éviter la saturation de WSL2.

---

## 2. Commandes Maven locales

### Tests unitaires, intégration & JaCoCo
```powershell
mvn clean test
mvn package
```
Le rapport JaCoCo est généré dans `target/site/jacoco/index.html`.

### Analyse SonarQube (sans écrire de token dans le code)
```powershell
$env:SONAR_TOKEN="<votre-token-sonarqube>"
mvn sonar:sonar -Dsonar.token=$env:SONAR_TOKEN
```

### Déploiement sur Nexus
```powershell
$env:NEXUS_USERNAME="admin"
$env:NEXUS_PASSWORD="<mot-de-passe-nexus>"
mvn deploy -s settings.xml -DskipTests
```

---

## 3. Docker (Build & Push Docker Hub)

### Construire l'image localement
```powershell
docker build -t student-management:0.0.1-SNAPSHOT .
```

### Pousser vers Docker Hub
```powershell
docker tag student-management:0.0.1-SNAPSHOT <dockerhub-user>/student-management:latest
docker login -u <dockerhub-user>
docker push <dockerhub-user>/student-management:latest
```

---

## 4. Configuration Jenkins

### Credentials à créer dans Jenkins (*Manage Jenkins → Credentials → System → Global*)
1. `github-creds` *(Username with password / Token)* : accès au dépôt `https://github.com/WitchYas/student-management.git`.
2. `sonar-token` *(Secret text)* : token généré dans SonarQube (*My Account → Security*).
3. `nexus-creds` *(Username with password)* : identifiants Nexus (`admin`).
4. `dockerhub-creds` *(Username with password)* : identifiants Docker Hub.
5. `aws-creds` *(AWS Credentials)* : Access Key ID & Secret Access Key IAM.

### Pipeline (`Jenkinsfile`)
Le `Jenkinsfile` exécute dans l'ordre :
1. Checkout GitHub
2. Build & Tests (`./mvnw -B clean package`) + rapports JUnit & JaCoCo
3. Analyse SonarQube (`SONAR_TOKEN` injecté par credential)
4. Déploiement Nexus (`NEXUS_USERNAME` / `NEXUS_PASSWORD` injectés par credential)
5. Build de l'image Docker
6. Push sur Docker Hub
7. Déploiement AWS (uniquement si le paramètre `DEPLOY_AWS=true` est coché)

---

## 5. Déploiement AWS (Terraform & Kubernetes)

> **Important** : Ne jamais stocker de clés AWS dans Git. Vérifier d'abord l'identité IAM :
> ```powershell
> aws sts get-caller-identity
> ```

### Option A — Infrastructure EC2 avec Terraform (`terraform/`)
```powershell
cd terraform
terraform init
terraform plan
# Après validation des coûts :
terraform apply
```
- **Ressources créées** : 1 Security Group (`8089`, `22`) + 1 instance EC2 `t3.micro` (éligible Free Tier AWS).

### Option B — Déploiement Kubernetes (`k8s/deployment.yaml`, `k8s/service.yaml`)
1. Créer le secret de base de données :
   ```bash
   kubectl create secret generic student-db-secret \
     --from-literal=datasource-url="jdbc:mysql://<DB_HOST>:3306/studentdb" \
     --from-literal=username="<DB_USER>" \
     --from-literal=password="<DB_PASSWORD>"
   ```
2. Remplacer `DOCKERHUB_USERNAME` dans `k8s/deployment.yaml` puis appliquer :
   ```bash
   kubectl apply -f k8s/deployment.yaml
   kubectl apply -f k8s/service.yaml
   ```
