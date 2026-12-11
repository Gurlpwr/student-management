# Runbook soutenance (vendredi) — Student Management DevOps

Objectif: redeployer rapidement le pipeline complet (Git/Jenkins/Maven+JUnit+JaCoCo/Sonar/Nexus/Docker/Kubernetes AWS EKS/Terraform/Prometheus+Grafana) sur AWS Academy Learner Lab.

## 0) Infos projet (ne pas chercher)
- Projet local: `C:\Users\MSI\Downloads\Projets Spring-20261129T150057Z-1-001\student-management\student-management`
- Repo GitHub: `https://github.com/Gurlpwr/student-management.git` (branche `feature/student-management`)
- Image Docker Hub: `maisaguizani/student-management`
- Jenkins local: http://localhost:8080 (user `admin`, mot de passe initial local: `46e4034672f94da09b8d728b0f449be7` ou voir `docker-compose`/volume Jenkins)
- Job Jenkins: `student-management` (pipeline Jenkinsfile; pendant debug on a utilisé un pipeline inline — le repo contient le Jenkinsfile corrigé)
- AWS account Lab: `036696046984`, region `us-east-1`, cluster EKS: `student-eks`

## 1) Démarrer l'environnement local
```powershell
cd "C:\Users\MSI\Downloads\Projets Spring-20261129T150057Z-1-001\student-management\student-management"
docker compose up -d
docker ps
```
Services: Jenkins :8080, SonarQube :9000, Nexus :8081, MySQL local :3306, Postgres sonar.

## 2) Démarrer AWS Academy Learner Lab
- Ouvrir Learner Lab, cliquer **Start Lab** (voyant vert), noter la région `us-east-1`.
- Cliquer **AWS Details** > **AWS CLI: Show** pour récupérer les 3 valeurs (temporaires, expirent à la fin de session):
  - `aws_access_key_id`
  - `aws_secret_access_key`
  - `aws_session_token` (obligatoire)

## 3) Mettre à jour les credentials Jenkins (à chaque nouvelle session Lab)
Jenkins > Manage Jenkins > Credentials > (global) :
- Secret text ID `aws-access-key-id` = valeur access key
- Secret text ID `aws-secret-access-key` = valeur secret key
- Secret text ID `aws-session-token` = valeur session token
- Username/Password ID `dockerhub-creds` = user Docker Hub + **Access Token** Docker Hub (Read/Write)
- (normalement déjà présents) `sonar-token`, `nexus-creds`

Ne jamais committer ces secrets.

## 4) (Optionnel mais recommandé) Vérifier l'accès AWS en local
Configurer les 3 variables dans le terminal PowerShell (copier depuis AWS Details), puis:
```powershell
$env:AWS_DEFAULT_REGION='us-east-1'
aws sts get-caller-identity
aws eks list-clusters --region us-east-1 --output table
```
Si ça répond, les creds sont OK.

## 5) Créer l'infra Kubernetes (Terraform / EKS)
Rôles IAM Learner Lab détectés (account 036696046984) — déjà dans `terraform/variables.tf`:
- cluster role: `c231366a5819305l18925333t1w036696-LabEksClusterRole-cmQC2DjNqZ7k`
- node role: `c231366a5819305l18925333t1w036696046-LabEksNodeRole-WEXqZlUlCfdv`
Si le lab change de compte/rôles, adapter `terraform/variables.tf` (voir `aws iam list-roles ...`).

```powershell
cd "C:\Users\MSI\Downloads\Projets Spring-20261129T150057Z-1-001\student-management\student-management\terraform"
terraform init
terraform apply -auto-approve
```
Attendu: cluster `student-eks` + node group `student-management-nodes` (2 x t3.medium) créés. Durée ~10-15 min.

Vérifier:
```powershell
aws eks update-kubeconfig --name student-eks --region us-east-1
kubectl get nodes -o wide
```

## 6) Lancer le pipeline Jenkins (déploiement complet)
Jenkins > job `student-management` > **Build with Parameters**:
- `PUSH_DOCKERHUB` = `true`
- `DEPLOY_AWS` = `true`
- `DOCKER_IMAGE` = `maisaguizani/student-management`
- `AWS_REGION` = `us-east-1`
- `EKS_CLUSTER_NAME` = `student-eks`
- `DB_URL` = `jdbc:mysql://host.docker.internal:3306/studentdb?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true` (ou laisser défaut)

Le pipeline fait: Checkout Git -> Maven clean package (JUnit + JaCoCo) -> SonarQube -> Nexus deploy -> Docker build/tag -> Push Docker Hub -> Deploy AWS EKS (kubectl apply app+mysql+monitoring) -> rollout status.

Build de référence réussi: **#13 SUCCESS**.

## 7) Vérifier le déploiement (preuves soutenance)
```powershell
aws eks update-kubeconfig --name student-eks --region us-east-1
kubectl get nodes
kubectl get pods -A
kubectl get svc -A
kubectl get svc -n monitoring
```

URLs (LoadBalancers AWS — les hostnames changeront à chaque redeploy):
- App API: `http://<APP-ELB>/student/students/getAllStudents` (HTTP 200, JSON)
- Swagger: `http://<APP-ELB>/student/swagger-ui/index.html`
- Grafana: `http://<GRAFANA-ELB>:3000` (login `admin` / `admin`, datasource Prometheus provisionnée; cliquer Skip au changement de mot de passe)
- Prometheus: `http://<PROM-ELB>:9090` (Status > Targets, requête `up`)

Test API rapide (PowerShell):
```powershell
$base="http://<APP-ELB>/student"
Invoke-RestMethod "$base/students/getAllStudents"
Invoke-RestMethod -Method Post -Uri "$base/students/createStudent" -ContentType "application/json" -Body '{"firstName":"Test","lastName":"User","email":"test@example.com","phone":"12345678","dateOfBirth":"2000-01-01","address":"Tunis"}'
Invoke-RestMethod "$base/students/getAllStudents"
```

Note navigateur: ouvrir `/getAllStudents` montre le visualiseur JSON ("Impression elegante") avec `[]` si vide — c'est normal.

## 8) Points/problèmes connus (et correctifs déjà appliqués)
- **AWS Learner Lab = creds temporaires** (3 clés, dont session token). Expirent à chaque fin de session -> remettre les 3 creds dans Jenkins + terminal.
- **Jenkinsfile** corrigé: 3 creds AWS (session token), install awscli/kubectl dans l'agent, `aws eks update-kubeconfig`, `set -e`, BOM UTF-8 supprimé, fallback `git checkout` (job inline), docker tag `latest` géré.
- **Terraform EKS** (pas EC2): utilise les rôles IAM existants du Lab (pas de création IAM). Subnets filtrés (exclut `us-east-1e`, non supporté par control plane EKS). Version K8s `1.31`.
- **Prometheus sur EKS**: le scrape direct kubelet `:10250` en HTTP renvoie 400. Fix appliqué: scrape via API server proxy (`/api/v1/nodes/$node/proxy/metrics` et `/metrics/cadvisor`) avec token SA + TLS. Config dans `k8s/monitoring/prometheus-config.yaml`.
- **Docker Hub push 401** = credential Jenkins `dockerhub-creds` mauvais/expiré -> utiliser un Access Token Docker Hub (Read/Write).
- **Console AWS bloquée** (`proxy.vocareum.com ERR_BLOCKED_BY_RESPONSE`): problème Vocareum, pas le déploiement. Re-cliquer bouton AWS du lab, session active, navigation privée/sans extension/VPN; sinon End Lab/Start Lab (puis recréer creds).
- **Coût AWS**: l'affichage `$0 of $50` peut avoir du délai, mais EKS + 2 EC2 t3.medium + 3 LoadBalancers coûtent tant qu'ils tournent.

## 9) Après la démo (OBLIGATOIRE pour économiser le budget)
Supprimer les LoadBalancers K8s puis détruire Terraform:
```powershell
$env:AWS_DEFAULT_REGION='us-east-1'
aws eks update-kubeconfig --name student-eks --region us-east-1
kubectl delete svc student-management-service -n default --ignore-not-found
kubectl delete svc grafana -n monitoring --ignore-not-found
kubectl delete svc prometheus -n monitoring --ignore-not-found
kubectl delete namespace monitoring --ignore-not-found

cd "C:\Users\MSI\Downloads\Projets Spring-20261129T150057Z-1-001\student-management\student-management\terraform"
terraform destroy -auto-approve
```
Vérifier:
```powershell
aws eks list-clusters --region us-east-1
aws ec2 describe-instances --region us-east-1 --query "Reservations[].Instances[].{Id:InstanceId,State:State.Name,Type:InstanceType}" --output table
aws elbv2 describe-load-balancers --region us-east-1 --output table
```
Attendu: aucun cluster, instances terminated, aucun LB.

## 10) Checklist soutenance (quoi montrer)
- Jenkins: pipeline stages verts (Git, Maven+JUnit/JaCoCo, Sonar, Nexus, Docker, Push Docker Hub, Deploy AWS EKS).
- SonarQube: dashboard projet.
- Nexus: artefact déployé.
- Docker Hub: image `maisaguizani/student-management` taggée.
- AWS/EKS: `kubectl get nodes/pods/svc -A`.
- App: Swagger + GET/POST student.
- Grafana: dashboard/datasource Prometheus, requête `up`.
- Prometheus: Targets UP + requête `up`.
- Terraform: fichiers + `terraform apply`/`destroy` (IaC).
- Expliquer le flux: commit Git -> Jenkins -> build/test/scan/publish -> image Docker -> deploy K8s sur EKS -> monitoring.