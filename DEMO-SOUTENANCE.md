# Runbook soutenance — Pipeline CI/CD complet (module Student)

> **Projet réel vérifié** : `Gurlpwr/student-management`, branche `feature/student-management`,
> dossier local `C:\Users\MSI\Downloads\Projets Spring-20261129T150057Z-1-001\student-management\student-management`.
>
> **Note sur « Bloc ».** Ce repo ne contient **aucune entité `Bloc`**. Les entités réelles sont
> `Student`, `Department`, `Course`, `Enrollment`. Le module validé en DTO + Mapper + Controller + tests
> est **`Student`** ; « Bloc » se remplace par « Student » pendant la soutenance.
>
> Ce qui a **réellement été testé** (jamais inventé) : `mvn clean test` = 20 tests OK ;
> webhook GitHub → Jenkins réels ; builds **#17 / #18 / #19 / #20** ; Docker Hub `:17`,`:18`,`:19`,`:latest` ;
> déploiement EKS `student-eks` + rollout + CRUD + Swagger ; SonarQube + Nexus ; échec contrôlé.

---

## 0. Checklist la veille et le matin

### Veille
- `git status` propre ; tout poussé sur `feature/student-management`.
- Re-tester `mvn clean test`.
- Rotationnner les tokens exposés ailleurs (Docker Hub, GitHub) si nécessaire.

### Le matin de la soutenance
```powershell
cd "C:\Users\MSI\Downloads\Projets Spring-20261129T150057Z-1-001\student-management\student-management"

# 1. Redemarrer toute la stack
docker compose up -d
docker ps                      # Jenkins :8080, Sonar :9000, Nexus :8081, student-mysql :3306

# 2. Verifier Jenkins / Sonar / Nexus
#    http://localhost:8080/login
#    http://localhost:9000/login
#    http://localhost:8081

# 3. (Optionnel local) Tests hors Jenkins
mvn clean test
```
- GitHub : le webhook permanent n'existe pas. On l'arme juste avant la démo (section 4).
- **AWS Academy (si déploiement EKS)** :
  1. Learner Lab → **Start Lab** (voyant vert), région `us-east-1`.
  2. **AWS Details → AWS CLI → Show** : récupérer les 3 valeurs **temporaires**.
  3. Jenkins → **Manage Jenkins → Credentials → System → Global credentials (unrestricted)**, mettre à jour
     (secret text) :
     - `aws-access-key-id`
     - `aws-secret-access-key`
     - `aws-session-token`
  4. Vérifier cluster :
     ```powershell
     aws sts get-caller-identity
     aws eks update-kubeconfig --name student-eks --region us-east-1
     kubectl get nodes
     kubectl get pods -A
     ```
     Si les nœuds/pods sont arrêtés ou si le cluster n'existe pas : voir section 8.
  5. Vérifier les autres credentials Jenkins existants : `dockerhub-creds` (Docker Hub + **access token**
     read/write), `sonar-token`, `nexus-creds`. **Aucun secret dans le code.**
- **Récupérer l'URL EKS actuelle** (le hostname LoadBalancer peut changer si le service a été recréé) :
  ```powershell
  kubectl get svc student-management-service -o jsonpath="{.status.loadBalancer.ingress[0].hostname}"
  ```

---

## 1. Schéma de l'architecture finale

### Application Spring Boot
```text
Client / Swagger
       |
       v
StudentController            (HTTP ; entrée/sortie = StudentDTO ; routes conservées)
       |            \
       | StudentDTO  \       JSON
       v              v
StudentMapper <------> Student (Entity JPA)
       |
       v
StudentService              (logique métier inchangée)
       |
       v
StudentRepository           (Spring Data JPA)
       |
       v
     MySQL                  (tables student / department / course / enrollment)
```

### CI/CD
```text
Developpeur
   |  1. modifier un fichier (ex. README.md)
   |  2. git add + git commit
   |  3. git push origin feature/student-management
   v
GitHub                                     repo Gurlpwr/student-management
   |  4. webhook push -> POST {tunnel}/github-webhook/
   v
Jenkins                                    job "student-management" ; trigger githubPush
   |  Checkout                             SCM Git, branche feature/student-management
   |  Build & Test (JDK 17 / Maven)        mvn clean package ; JUnit + Mockito + JaCoCo ; 20 tests
   |  SonarQube Analysis                   mvn sonar:sonar (projet student-management)
   |  Deploy to Nexus                      mvn deploy -> maven-snapshots
   |  Build Docker Image                   docker build -t maisaguizani/student-management:<BUILD>
   |  Push to Docker Hub                   docker push :<BUILD> + :latest       [PUSH_DOCKERHUB]
   |  Deploy to AWS (EKS)                  kubectl apply + rollout              [DEPLOY_AWS]
   v
Docker Hub -> EKS (cluster student-eks, namespace default, service LoadBalancer) -> MySQL
   +  monitoring namespace : Prometheus + Grafana (si DEPLOY_AWS=true)
```

- **Webhook** = mécanisme *déclencheur* de Jenkins ; ce n'est **pas** une étape Maven/Jenkinsfile.
- **DTO** appartient à l'*application* ; **Jenkinsfile** appartient au *pipeline*.
- **Jenkinsfile** est lu **depuis GitHub** (Pipeline from SCM), chemin `Jenkinsfile`, pas un script inline.

---

## 2. Liens d'ouverture de tout le pipeline

### GitHub
| Ressource | URL |
|---|---|
| Repo | http://github.com/Gurlpwr/student-management → https://github.com/Gurlpwr/student-management |
| Branche | https://github.com/Gurlpwr/student-management/tree/feature/student-management |
| Jenkinsfile | https://github.com/Gurlpwr/student-management/blob/feature/student-management/Jenkinsfile |
| Webhooks | https://github.com/Gurlpwr/student-management/settings/hooks |
| Webhook endpoint attendu | `https://<URL_PUBLIQUE>/github-webhook/` |

### Jenkins (local)
| Ressource | URL |
|---|---|
| Accueil | http://localhost:8080 |
| Connexion | http://localhost:8080/login |
| Job `student-management` | http://localhost:8080/job/student-management |
| Build with Parameters | http://localhost:8080/job/student-management/buildWithParameters |
| Console du build N | http://localhost:8080/job/student-management/N/console |
| Tests (JUnit) du build N | http://localhost:8080/job/student-management/N/testReport |
| Artefacts (jar + JaCoCo) | http://localhost:8080/job/student-management/N/artifact/ |
| Credentials | http://localhost:8080/manage/credentials/store/system/domain/_/ |
| Script console (ne pas montrer) | http://localhost:8080/manage/script |

### Qualité / artefacts
| Outil | URL |
|---|---|
| **SonarQube** | http://localhost:9000 |
| Dashboard projet | http://localhost:9000/dashboard?id=student-management |
| **Nexus** | http://localhost:8081 |
| Browse `maven-snapshots` | http://localhost:8081/#browse/browse:maven-snapshots |
| Artefacts Maven `tn.esprit.student-management` | `http://localhost:8081/repository/maven-snapshots/tn/esprit/student-management/0.0.1-SNAPSHOT/` |
| **Docker Hub** | https://hub.docker.com/r/maisaguizani/student-management/tags |

### Application déployée (AWS EKS) — remplacer `<APP-ELB>`
> Valeur actuelle testée (peut changer) :
> `ab0bde00e17a84b6dba6307ad2072033-938045825.us-east-1.elb.amazonaws.com`

Soit `BASE = http://<APP-ELB>/student`

| Ressource | URL |
|---|---|
| **Swagger UI** | `BASE/swagger-ui/index.html` |
| OpenAPI JSON | `BASE/v3/api-docs` |
| API base | `BASE` (contient déjà `/student`) |
| Endpoints Student | `BASE/students/...` |
| Tous les étudiants | `BASE/students/getAllStudents` |
| Un étudiant | `BASE/students/getStudent/{id}` |
| Créer | `POST BASE/students/createStudent` |
| Modifier | `PUT BASE/students/updateStudent` |
| Supprimer | `DELETE BASE/students/deleteStudent/{id}` |

> Contexte servlet Spring Boot : `server.servlet.context-path=/student`. Le Swagger-UI est sous `/student`, l'API sous `/student/students`.

**URLs concrètes testées (instance actuelle)**
```text
Swagger : http://ab0bde00e17a84b6dba6307ad2072033-938045825.us-east-1.elb.amazonaws.com/student/swagger-ui/index.html
API     : http://ab0bde00e17a84b6dba6307ad2072033-938045825.us-east-1.elb.amazonaws.com/student/students/getAllStudents
```

### Application en local
```text
Swagger : http://localhost:8089/student/swagger-ui/index.html
API     : http://localhost:8089/student/students/getAllStudents
```

### Monitoring déployé sur EKS (namespace `monitoring`, si DEPLOY_AWS=true)
| Outil | URL | Login |
|---|---|---|
| **Grafana** | `http://<GRAFANA-ELB>:3000` | `admin` / `admin` (mot de passe changeable au premier login) |
| **Prometheus** | `http://<PROMETHEUS-ELB>:9090` | — |
```powershell
kubectl get svc -n monitoring
```
Grafana a une datasource Prometheus provisionnée ; requête d'exemple `up`.

---

## 3. Mots de passe et identifiants

> **Environnement local uniquement.** Ne rien committer. Ne pas réutiliser ces accès hors de cette machine.
> En soutenance, dire : « aucun secret n'est dans le code, tout passe par Jenkins Credentials. »

| Service | Login | Mot de passe / token | Remarque |
|---|---|---|---|
| **Jenkins** | `admin` | `46e4034672f94da09b8d728b0f449be7` | = `initialAdminPassword` local du conteneur ; **pas** dans le code |
| **SonarQube** | `demo` | `Soutenance2026!` | compte démo admin créé ; admin original non exposé |
| **Nexus** | `demo` | `Soutenance2026!` | compte démo `nx-admin` ; admin original non exposé ; `nexus-creds` reste celui utilisé par Jenkins |
| **Grafana** | `admin` | `admin` | `GF_SECURITY_ADMIN_USER/PASSWORD` du manifeste ; proposer un changement |
| **MySQL local** | `root` | *(vide)* | `MYSQL_ALLOW_EMPTY_PASSWORD=yes` ; DB `studentdb` ; app utilise compte vide en local |
| **MySQL EKS** | voir `k8s/mysql-secret.yaml` | `student123` (password) / `root123` (root) | manifeste démo ; **non** exposer en prod |
| **Docker Hub** | `maisaguizani` | **access token** dans `dockerhub-creds` | credential Jenkins ; à roter après démo |
| **GitHub** | compte Git local | token via **Git Credential Manager** | lu par le script webhook ; jamais imprimé ; scope `repo` / `admin:repo_hook` requis |
| **AWS** | 3 secrets Jenkins `aws-*` | **temporaires** Learner Lab | `aws-access-key-id`, `aws-secret-access-key`, `aws-session-token` ; expirent en fin de session |

### Credentials Jenkins à vérifier
`dockerhub-creds`, `sonar-token`, `nexus-creds`, `aws-access-key-id`, `aws-secret-access-key`,
`aws-session-token`. Chemin : *Manage Jenkins → Credentials → System → Global credentials (unrestricted)*.

---

## 4. Scénario webhook : modifier un fichier (README) → push → pipeline

### Pré-requis
- Jenkins up ; trigger *GitHub hook trigger for GITScm polling* actif sur le job.
- `cloudflared` disponible (local `C:\Users\MSI\AppData\Local\Temp\opencode\cloudflared.exe`, ou `ngrok http 8080` en alternative).
- Token GitHub dans Git Credential Manager (`git push` fonctionne) ; scope `admin:repo_hook` ou `repo`.

### Méthode recommandée : script
```powershell
cd "C:\Users\MSI\Downloads\Projets Spring-20261129T150057Z-1-001\student-management\student-management"

# 1. ARMER le webhook temporaire (tunnel + hook GitHub)
.\demo\start-webhook.ps1
#    -> affiche Payload URL : https://xxxx.trycloudflare.com/github-webhook/  + hook id

# 2. FAIRE LA MODIFICATION (exemple : README.md)
Add-Content README.md "`n<!-- Demo pipeline $(Get-Date -Format o) -->"

# 3. COMMIT + PUSH sur la branche configurée
git checkout feature/student-management     # si besoin
git pull
git add README.md                           # (ou : git add . )
git commit -m "demo pipeline webhook"
git push origin feature/student-management

# 4. OBSERVER
#    Jenkins : http://localhost:8080/job/student-management
#    Console : http://localhost:8080/job/student-management/<N>/console
#    Cause du build : "Started by GitHub push by <ton-login-github>"

# 5. DE-ARMER a la fin
.\demo\stop-webhook.ps1
```

### Méthode manuelle (sans script) — GitHub + tunnel
```powershell
cloudflared tunnel --url http://localhost:8080
#    ou : ngrok http 8080     -> URL publique https://xxxx
```
GitHub → *Settings → Webhooks → Add webhook* :
- **Payload URL** : `https://xxxx/github-webhook/`
- **Content type** : `application/json`
- **Secret** : vide
- **Events** : *Just the push event*
- **Active** : oui

Puis les mêmes `git add` / `git commit` / `git push`.
Côté Jenkins, vérifier que le job pointe la **branche `*/feature/student-management`** et le repo
`https://github.com/Gurlpwr/student-management.git`, trigger `githubPush`, pipeline *Jenkinsfile* `scriptPath=Jenkinsfile`.

### Ce que l'on observe pendant le build
```text
Declarative: Checkout SCM / Checkout
Build & Test (JDK 17 / Maven)   -> Tests run: 20, Failures: 0, Errors: 0
SonarQube Analysis              -> ANALYSIS SUCCESSFUL (dashboard student-management)
Deploy to Nexus                 -> Uploading student-management-*.jar -> maven-snapshots
Build Docker Image              -> Successfully tagged maisaguizani/student-management:<N>
Push to Docker Hub              -> N pushed ; latest pushed
Deploy to AWS (EKS)             -> skipped due to when conditional   (si DEPLOY_AWS=false)
                                   successfully rolled out          (si DEPLOY_AWS=true)
Finished: SUCCESS
```

### « Tout le pipeline » inclut le déploiement EKS ?
- Un push webhook ordinaire déclenche le pipeline, mais **`DEPLOY_AWS=false` par défaut** →
  Docker Hub oui, EKS non.
- Pour démontrer le déploiement EKS après le test webhook : Jenkins → *Build with Parameters*
  → `DEPLOY_AWS=true`, `PUSH_DOCKERHUB=true` → **Build**. (Creds AWS session valides requis.)
- Ou, pour qu'**un simple push** déploie : changer temporairement le `defaultValue` de `DEPLOY_AWS`
  dans le Jenkinsfile, pousser, revert après la démo. **Non recommandé** (toute poussée déploierait).

### Tester la remontée d'erreur (échec contrôlé)
```powershell
# Option locale immediate
#   ajouter un test temporaire qui echoue (ex. assertEquals(1,2)) ; mvn test -> BUILD FAILURE ; revert

# Option pipeline (webhook arme)
Add-Content src\test\java\tn\esprit\studentmanagement\ControlledFailureTest.java `
  "package tn.esprit.studentmanagement;..."
git add .
git commit -m "test echec controle"
git push origin feature/student-management
# -> le build devient FAILURE ; les stages apres Build & Test sont skipped ; RIEN n'est pushe/deploye

# Revert
git revert HEAD ; git push origin feature/student-management      # -> nouveau build vert
```
Rappel : ne pas « forcer le succès » ; `set -e` + stage `sh` non nul = pipeline stop. **Les erreurs ne sont pas masquées.**

---

## 5. Tester le module déployé sur AWS avec Swagger

**URL (remplacer `<APP-ELB>`, concrete ci-dessus testée) :**
```text
http://<APP-ELB>/student/swagger-ui/index.html
```

### CRUD complet pas à pas (Swagger UI)
1. Ouvrir la page Swagger.
2. **GET `/students/getAllStudents`** → *Try it out* → *Execute* → HTTP 200 (JSON liste).
3. **POST `/students/createStudent`** → *Try it out*, body :
   ```json
   {
     "firstName": "Demo",
     "lastName": "Soutenance",
     "email": "demo.soutenance@example.com",
     "phone": "12345678",
     "dateOfBirth": "2000-01-01",
     "address": "Tunis",
     "departmentId": null
   }
   ```
   → *Execute* → HTTP 200 ; réponse `StudentDTO` ; **noter `idStudent`** (ex. `N`).
4. **GET `/students/getStudent/{id}`** → `id` = N → verifier les champs retournés.
5. **PUT `/students/updateStudent`** → body :
   ```json
   {
     "idStudent": N,
     "firstName": "Demo",
     "lastName": "Soutenance-Modified",
     "email": "demo.soutenance@example.com",
     "phone": "12345678",
     "dateOfBirth": "2000-01-01",
     "address": "Sfax",
     "departmentId": null
   }
   ```
   → *Execute* → réponse `lastName=Soutenance-Modified`, `address=Sfax`.
6. **GET `/students/getStudent/{id}`** → re-vérifier.
7. **DELETE `/students/deleteStudent/{id}`** → `id` = N → *Execute* → HTTP 200.
8. **GET `/students/getStudent/{id}`** → l'entité n'existe plus. **Important :** cette implémentation renvoie
   **HTTP 200 avec un corps vide** (pas un 404) ; le log applicatif indique « Student N not found ».

### Schémas Swagger
- `StudentDTO` : `idStudent`, `firstName`, `lastName`, `email`, `phone`, `dateOfBirth`, `address`, `departmentId`.
- L'entité JPA `Student` **n'est pas exposée**. `departmentId` est un `Long` (pas l'objet `Department`) ;
  si `departmentId` est renseigné, le mapper crée une référence `Department{id}`.

---

## 6. Tester le module avec Postman

1. Postman → *Import* → choisir `demo/Student-Management.postman_collection.json`.
2. Ouvrir les variables de la collection :
   - `baseUrl` : `http://<APP-ELB>/student`  (EKS) ou `http://localhost:8089/student` (local)
   - `studentId` : laissé vide (rempli automatiquement).
3. **Lancer les requêtes dans l'ordre** (ou *Run collection*) :
   `GET all → GET id → POST create → GET created → PUT update → GET updated → DELETE → GET after delete`.
4. Pour `POST create`, un test Postman récupère `idStudent` et remplit `studentId`.
5. Content-Type `application/json`. Sur l'API publique HTTP sans Swagger, `curl` reste possible.

### Équivalents `curl` (PowerShell `curl.exe`)
```powershell
$BASE="http://<APP-ELB>/student"        # ou http://localhost:8089/student

curl.exe -s "$BASE/students/getAllStudents"

'{"firstName":"Demo","lastName":"Soutenance","email":"demo.soutenance@example.com","phone":"12345678","dateOfBirth":"2000-01-01","address":"Tunis","departmentId":null}' `
  | Set-Content $env:TEMP\stu.json -Encoding ascii
$c=curl.exe -s -X POST "$BASE/students/createStudent" -H "Content-Type: application/json" --data-binary "@$env:TEMP\stu.json"
$id=($c|ConvertFrom-Json).idStudent
$id

curl.exe -s "$BASE/students/getStudent/$id"

('{\"idStudent\":'+$id+',\"firstName\":\"Demo\",\"lastName\":\"Soutenance-Modified\",\"email\":\"demo.soutenance@example.com\",\"phone\":\"12345678\",\"dateOfBirth\":\"2000-01-01\",\"address\":\"Sfax\",\"departmentId\":null}' -replace '\\','') `
  | Set-Content $env:TEMP\stu2.json -Encoding ascii
# simpler : ecrire le JSON depuis PowerShell
@{ idStudent=[int]$id; firstName="Demo"; lastName="Soutenance-Modified"; email="demo.soutenance@example.com"; phone="12345678"; dateOfBirth="2000-01-01"; address="Sfax"; departmentId=$null } `
  | ConvertTo-Json | Set-Content $env:TEMP\stu2.json -Encoding ascii
curl.exe -s -X PUT "$BASE/students/updateStudent" -H "Content-Type: application/json" --data-binary "@$env:TEMP\stu2.json"

curl.exe -s -X DELETE "$BASE/students/deleteStudent/$id"
```

---

## 7. Lancer l'application en local (sans EKS)

```powershell
cd "C:\Users\MSI\Downloads\Projets Spring-20261129T150057Z-1-001\student-management\student-management"

docker start student-mysql 2>$null   # ou docker compose up -d (MySQL + CI/CD)
mvn spring-boot:run                  # ou : mvn -DskipTests package ; java -jar target\student-management-0.0.1-SNAPSHOT.jar

mvn clean test                       # 20 tests
```
Swagger local : `http://localhost:8089/student/swagger-ui/index.html`.
`application.properties` : MySQL `localhost:3306/studentdb`, `root` + mot de passe vide, `hibernate.ddl-auto=update`.

---

## 8. Vérifier / redéployer EKS

```powershell
aws eks update-kubeconfig --name student-eks --region us-east-1
kubectl get nodes -o wide
kubectl get pods -A -o wide
kubectl get svc -A -o wide
kubectl rollout restart deployment/student-management     # redeploiement sans rebuild
kubectl rollout status  deployment/student-management
kubectl logs deployment/student-management --tail=50
```

**Redéployer la dernière image sans nouveau build :** `kubectl set image deployment/student-management student-management=maisaguizani/student-management:latest` puis `rollout status`.
**Redéployer un nouveau build :** lancer Jenkins `DEPLOY_AWS=true` (le stage pousse `:<BUILD>` et pinne l'image).
**Si cluster/nœuds absents :** Learner Lab starté + session active ? `terraform init ; terraform apply -auto-approve` dans `terraform/` (voir `SOUTENANCE-RUNBOOK.md`), puis `kubectl apply -f k8s/`. Attention, ~10-15 min.

---

## 9. Ce que dire au professeur, composant par composant

| Composant | Rôle | Exemple dans le code | Question possible + réponse clé |
|---|---|---|---|
| **DTO** | contrat REST séparé de la DB | `StudentDTO` (record Java 17) | « Pourquoi ne pas exposer l'entité ? » → couplage DB/API, champs internes (`enrollments`, `department` objet), cycles JSON, sécurité, versionning API |
| **Entity** | classe JPA persistée | `Student` `@Entity`, `@ManyToOne department`, `@OneToMany enrollments`, `idStudent` | « `LAZY` vs `EAGER` ? » → risque N+1 / lazy-loading ; `open-in-view` activé ici |
| **Mapper** | conversion Entity ↔ DTO | `StudentMapper.toDTO`, `toEntity`, `updateEntity`, `departmentId` | « Un champ est-il oublié ? » → `StudentMapperTest` vérifie tous les champs ; `departmentId` au lieu de l'objet |
| **Controller** | HTTP, appelle le service | `@RestController @RequestMapping("/students")` | « Controller vs Service ? » → HTTP/JSON/DTO vs logique métier ; routes conservées |
| **Service** | logique métier | `StudentService`, `IStudentService` (inchangés) | « Que tester en Mockito ? » → `StudentServiceMockitoTest`, repository mocké ; `when(repo.save(...))... ; verify(...)` |
| **Repository** | accès données | `StudentRepository extends JpaRepository` | « Qui génère le SQL ? » → Spring Data + Hibernate ; pas de SQL manuel |
| **MySQL** | persistance | `studentdb`, table `student` | « `hibernate.ddl-auto=update` ? » → OK en étude ; `validate`/`none` + migrations (Flyway/Liquibase) en prod |
| **Mapper vs service** | — | — | « Le service sait-il que c'est REST ? » → non, il manipule l'entité ; le controller traduit DTO ↔ entité |

### Chemin d'une requête REST (ex. `POST`)
```text
1. Client/Swagger envoie JSON = StudentDTO  ->  POST /student/students/createStudent
2. StudentController.createStudent(StudentDTO dto)
3. StudentMapper.toEntity(dto)              -> entité Student (+ reference Department si departmentId)
4. StudentService.saveStudent(entity)       -> logique metier
5. StudentRepository.save(entity)           -> Hibernate SQL INSERT (id generated)
6. StudentMapper.toDTO(saved)               -> StudentDTO de reponse
7. JSON = StudentDTO
```
**GET :** `StudentRepository.find...` → entité → `StudentMapper.toDTO`.
**PUT :** charger entité existante → `StudentMapper.updateEntity(dto, existing)` → `save`.
**DELETE :** `StudentService.deleteStudent(id)` → `repository.delete(...)`. Retour void ; GET ensuite = corps vide (pas 404).

### Tests Mockito
```java
@ExtendWith(MockitoExtension.class)
class StudentServiceMockitoTest {
    @Mock StudentRepository repository;      // dependance simulee
    @InjectMocks StudentService service;     // service teste

    @Test
    void shouldReturnAllStudents() {
        when(repository.findAll()).thenReturn(List.of(student));   // arrange
        assertEquals(1, service.getAllStudents().size());          // act + assert
        // verify(repository, times(1)).findAll();
    }
}
```
**Unitaire** (service, mocks) vs **intégration** (`StudentIntegrationTest`, `StudentServiceSpringBootTest`,
MySQL + HTTP réels). **Conversion** testée par `StudentMapperTest`. **Controller** testé par `StudentControllerTest`
(MockMvc, `@MockitoBean`, `@Import(StudentMapper.class)`), pas besoin de DB.

### Webhook
- GitHub `push` event → POST `/github-webhook/` (slash final) avec JSON, content-type `application/json`.
- Tunnel public si Jenkins local : `cloudflared tunnel --url http://localhost:8080` ou `ngrok http 8080`.
- Jenkins `githubPush()` trigger ; build only si push sur **branche configurée**.
- Aucun webhook permanent préservé : **désarmer en fin de démo**, car l'URL du tunnel est temporaire.
- Les vieux webhooks pointant vers ngrok morts ne gênent pas mais ne servent à rien ; les supprimer.

### Jenkinsfile stage par stage
| Stage | Commande / action | Condition |
|---|---|---|
| `Checkout` | `checkout scm` (SCM Git, branche `feature/student-management`, `Jenkinsfile`) | — |
| `Build & Test` | `mvn -B clean package` (JUnit + Mockito + JaCoCo `test` ; `surefire` ; `jacoco report`) | obligatoire ; `set -e` |
| | `junit`, `jacoco`, `archiveArtifacts` (`target/*.jar`, `target/site/jacoco`) | `post always` |
| `SonarQube Analysis` | `mvn sonar:sonar -Dsonar.host.url=... -Dsonar.token=$SONAR_TOKEN` | `sonar-token` |
| `Deploy to Nexus` | `mvn deploy -s settings.xml` -> `maven-snapshots` | `nexus-creds` |
| `Build Docker Image` | `docker build -t img:BUILD` ; `docker tag img:BUILD img:latest` | Docker socket monté |
| `Push to Docker Hub` | `docker login` ; `docker push :BUILD` ; `docker push :latest` ; `docker logout` | `PUSH_DOCKERHUB` + `dockerhub-creds` |
| `Deploy to AWS (EKS)` | `aws eks update-kubeconfig` ; `kubectl apply -f k8s/...` ; `kubectl set image` ; `rollout status` ; monitoring | `DEPLOY_AWS` + creds AWS `aws-*` |
| `post.always` | `cleanWs()` | — |

### GitHub ↔ Jenkins ↔ Maven ↔ Docker
GitHub = source of truth (code + Jenkinsfile). Webhook = déclencheur. Jenkins = orchestrateur ; il checkout,
appelle Maven, publie tests/artefacts, construit Docker, pousse Docker Hub, déploie K8s. Maven = build + tests +
artefact JAR + sonar + deploy Nexus. Docker = image immuable `maisaguizani/student-management:<BUILD>` (+ `:latest`).
EKS pulls `:<BUILD>`. Docker Hub ne reçoit les images que si `PUSH_DOCKERHUB`. EKS ne reçoit que si `DEPLOY_AWS`.
Une étape **obligatoire** qui échoue **stoppe** le pipeline ; `set -e` ; pas de `|| true` sur les étapes critiques.

---

## 10. Ce qui a réellement été testé (statut)

| Fonctionnalité | Statut | Preuve |
|---|---|---|
| DTO (record) + Mapper + Controller + Service + Repository | **OK** | `mvn clean test`, 20 tests |
| CRUD HTTP réel (create/get/update/getAll/delete) | **OK** local + EKS | JSON `StudentDTO` |
| Swagger / OpenAPI | **OK** local + EKS | HTTP 200 `/swagger-ui/index.html`, `/v3/api-docs` |
| `mvn clean test` | **OK** | **20 tests, 0 échec** |
| Pipeline Jenkinsfile **from SCM GitHub** | **OK** | « Obtained Jenkinsfile from git … Gurlpwr/student-management.git », branche `feature/student-management` |
| Webhook GitHub → Jenkins `/github-webhook/` | **OK (testé)** | builds `Started by GitHub push by maissaguizani53-star` |
| Jenkins **SCM pipeline rejoué** après conversion + cold restart | **OK** (builds 17/18) + SCM (#19/#20) | voir console |
| SonarQube Analysis | **OK** | `ANALYSIS SUCCESSFUL`, dashboard `student-management` |
| Deploy to Nexus | **OK** | `maven-snapshots`, `tn.esprit.student-management`, `maven-metadata`, `*.jar`/`*.pom` |
| Build Docker Image | **OK** | `maisaguizani/student-management:N` |
| Push Docker Hub (`:N` + `:latest`) | **OK** | tags `17`,`18`,`19`,`latest` ; `docker push` réussi |
| Deploy EKS (nouvelle version, `DEPLOY_AWS=true`) | **OK** | build #18 rollout `student-management:18`, pod Running, CRUD + Swagger EKS |
| Grafana + Prometheus (monitoring) | **OK** (déploiement + HTTP `:3000`/`:9090`) | namespace `monitoring`, rollouts `|| true`, données cadvisor/Prometheus kubelet documentées |
| Échec contrôlé | **OK** | `mvn` test `BUILD FAILURE` ; pipeline `FAILURE` stops ; revert vert |
| Cluster EKS toujours actif aujourd'hui | voir `kubectl get pods -A` | session AWS courante |
| Webhook permanent | **non** | tunnel temporaire ; **à réarmer** aujourd'hui ; **à supprimer** après |

---

## 11. Erreurs rencontrées et solutions

| Erreur | Cause | Solution |
|---|---|---|
| Pas de `Bloc` dans le repo | projet `student-management` | module `Student` (équivalent DTO/Mapper/Controller/Service/Repository) ; ne pas créer de fausse entité `Bloc` |
| Entité JPA exposée en REST | pas de DTO | `StudentDTO` + `StudentMapper`, routes conservées |
| `@MockBean` déprécié (Boot 3.5) | nouvelle API de test | `@MockitoBean` |
| `mvn test` intégration sans DB | MySQL arrêté | `student-mysql` up ; en Jenkins, `DB_URL` + MySQL `host.docker.internal` |
| **Fermeture/réouverture** | cold restart `docker compose down/up` | volumes conservés ; Jenkins/Sonar/Nexus/MySQL revérifiés |
| Trigger absent `<triggers/>` | job sans webhook | ajout `com.cloudbees.jenkins.GitHubPushTrigger` (`githubPush()`) ; config POST avec crumb Jenkins + cookie ; **re-lecture vérifiée** |
| **Job inline vs SCM** | pipeline script inline (identique au repo) | conversion en `CpsScmFlowDefinition`, repo `Gurlpwr/student-management.git`, branche `feature/student-management`, `scriptPath=Jenkinsfile`, `lightweight=true`, **test build** |
| `403` POST config Jenkins | CSRF | `Jenkins-Crumb` + cookie (`crumbIssuer/api/json`) + admin |
| `/build` renvoie `400` | job paramétré | `/buildWithParameters` |
| **Docker Hub push `failed to copy` / `use of closed network connection`** | réseau transitoire vers registry | re-run du build ; `docker push` direct pour confirmer ; image poussée `:19` ; vérifier accès registry + token `dockerhub-creds` |
| **Docker Hub push `401` / `denied`** | token expiré/faux ; pas scope read/write | renouveler **Docker Hub access token** ; mettre à jour `dockerhub-creds` ; **rotationner tout token exposé** |
| **Sonar `401` admin** | mot de passe admin inconnu | compte démo `demo`/`Soutenance2026!` ; credential Jenkins `sonar-token` pour pipeline |
| **Nexus `401`** | mot de passe admin inconnu | compte démo `demo`/`Soutenance2026!` ; pipeline utilise `nexus-creds` ; browse anonyme possible |
| Creds AWS **expirés** (`InvalidClientTokenId`, `ExpiredToken`, `NoCredentials`) | session AWS Academy finie | Start Lab ; mettre à jour `aws-access-key-id`, `aws-secret-access-key`, `aws-session-token` ; `aws sts get-caller-identity` |
| `Unknown kubectl command` / kubectl absent | pas installé localement / PATH | `export PATH=/var/jenkins_home/bin:$PATH` (Jenkins) ; local `aws eks ...` + kubectl ; kubeconfig `aws eks update-kubeconfig` |
| EKS cluster / nodes down | session Lab arrêtée ; pas provisionné | Start Lab ; `kubectl get nodes` ; `terraform apply` (long) |
| `ImagePullBackOff` | image pas poussée / privé / tag faux | `PUSH_DOCKERHUB=true` ; image `maisaguizani/student-management:<BUILD>` existe sur Hub ; tag `latest` |
| `CrashLoopBackOff` (app) | DB MySQL pas prête / secret | `kubectl apply k8s/mysql-*` ; `k8s/mysql-secret.yaml` ; `kubectl logs` |
| `Deploy to AWS` skipped | `DEPLOY_AWS=false` **ou** erreur plus tôt | lancer *Build with Parameters* `DEPLOY_AWS=true` avec creds valides ; vérifier stage en échec plus tôt |
| App 404 / Swagger introuvable | context-path | `/student`, Swagger `/student/swagger-ui/index.html`, API `/student/students` |
| GET après DELETE renvoie vide | implémentation renvoie `null`, HTTP 200 | ne pas attendre 404 ; vérifier absence dans `getAllStudents` ; le log « Student N not found » |
| Webhook **non déclenché** | hook supprimé ; tunnel arrêté ; URL sans `/github-webhook/` ; mauvaise branche ; secret mismatch ; push rejeté localement | `start-webhook.ps1` ; vérifier *GitHub → Webhooks → Recent Deliveries* (réponses `200`) ; `kubectl`-free check `curl $TUNNEL/login` ; `git push` output réellement OK |
| `Push to Docker Hub` lent | grosse couche `app.jar` ; réseau | laisser finir ; retry ; vérifier `docker login` `Login Succeeded` |
| Encodage / accents en console | logs du repo sans accents / console PowerShell | irrélevant pour la démo ; fichiers source UTF-8 sans BOM ; contenu du repo historique en mojibake hors périmètre |

---

## 12. Après la démo

```powershell
.\demo\stop-webhook.ps1            # supprimer webhook + tunnel
# Supprimer webhooks morts anciens (ngrok) si tu veux nettoyer le repo GitHub
```
**Coût AWS** (EKS + 2 nœuds + LoadBalancers) : arrêter si pas besoin.
```powershell
$env:AWS_DEFAULT_REGION='us-east-1'
aws eks update-kubeconfig --name student-eks --region us-east-1
kubectl delete svc student-management-service -n default --ignore-not-found
kubectl delete svc grafana prometheus -n monitoring --ignore-not-found
# terraform destroy -auto-approve   (dans terraform/, si tu veux supprimer le cluster)
```
**Credentials :** rotationner Docker Hub token, supprimer les secrets temporaires, restaurer les anciens mots de passe si modifiés,
end session AWS. **Locaux :** `docker compose down` (les volumes restent ; `down -v` efface, confirmation requise).

---

## 13. Références

- `MISSION-BLOC-ADAPTEE-STUDENT.md` — mission DTO/Mapper/Controller + tests + pipeline + schémas + Q&A
- `SOUTENANCE-RUNBOOK.md` — runbook AWS Academy / Terraform existant
- `Jenkinsfile`, `Dockerfile`, `docker-compose.yml`, `k8s/`, `terraform/`, `settings.xml`
- `demo/start-webhook.ps1`, `demo/stop-webhook.ps1`, `demo/Student-Management.postman_collection.json`
- Code : `StudentDTO`, `StudentMapper`, `StudentController`, `StudentService`, `StudentRepository`, `Student`, `Department`, `Course`, `Enrollment`
- Tests : `StudentMapperTest`, `StudentControllerTest`, `StudentIntegrationTest`, `StudentServiceMockitoTest`, `StudentServiceSpringBootTest`, `StudentManagementApplicationTests`
