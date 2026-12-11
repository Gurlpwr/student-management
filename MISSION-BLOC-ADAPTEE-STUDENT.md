# Mission « module Bloc » — adaptée au repo initial `student-management`

> **Important (mapping).** Le repo initial `Gurlpwr/student-management` ne contient **aucune entité `Bloc`**.
> Ses entités réelles sont `Student`, `Department`, `Course`, `Enrollment`.
> Le module équivalent (même architecture, déjà couvert par des tests Mockito) est **`Student`**.
> Tous les livrables ci-dessous appliquent donc la mission au module **Student**, sans créer de fausse entité `Bloc`.

| Mission (Bloc) | Réalisé (Student) |
|---|---|
| `BlocController` | `StudentController` |
| `BlocDTO` | `StudentDTO` (record) |
| `BlocMapper` | `StudentMapper` |
| `BlocService` | `StudentService` (inchangé) |
| `BlocRepository` | `StudentRepository` (inchangé) |
| routes `/api/blocs/...` | routes existantes `/students/...` **conservées** |

---

## 1) Fichiers examinés et modifiés

### Examinés
- `pom.xml` — Spring Boot **3.5.5**, Java **17**, JPA/Web/Log4j2/Lombok/Swagger/JaCoCo/Sonar.
- `src/main/java/.../entities/Student.java` — champs réels : `idStudent, firstName, lastName, email, phone, dateOfBirth, address, department, enrollments`.
- `entities/Department.java`, `Course.java`, `Enrollment.java` — relations JPA.
- `controllers/StudentController.java` — exposait directement l'entité `Student`.
- `services/IStudentService.java`, `services/StudentService.java` — logique métier.
- `repositories/StudentRepository.java`.
- `src/main/resources/application.properties` — MySQL local, port `8089`, context `/student`.
- `src/test/java/.../services/StudentServiceMockitoTest.java` et `StudentServiceSpringBootTest.java`.
- `Jenkinsfile` — pipeline CI/CD existant.
- `Dockerfile`, `k8s/`, `terraform/` (existants, non modifiés).

### Modifiés / ajoutés

| Fichier | Action |
|---|---|
| `src/main/java/.../dto/StudentDTO.java` | **Ajouté** (record Java 17) |
| `src/main/java/.../mapper/StudentMapper.java` | **Ajouté** (`toDTO`, `toEntity`, `updateEntity`) |
| `src/main/java/.../controllers/StudentController.java` | **Modifié** (DTO en entrée/sortie, routes conservées) |
| `src/test/java/.../mapper/StudentMapperTest.java` | **Ajouté** (5 tests) |
| `src/test/java/.../controllers/StudentControllerTest.java` | **Ajouté** (5 tests, MockMvc) |
| `src/test/java/.../StudentIntegrationTest.java` | **Ajouté** (CRUD HTTP réel) |
| `StudentService` / `StudentRepository` / entités JPA / base | **Non modifiés** (logique conservée) |

Commit poussé : **`596209d`** sur `feature/student-management`.

---

## 2) Jenkinsfile final

Le Jenkinsfile existant est déjà fonctionnel (prouvé par le build **#16 SUCCESS** déclenché par webhook).
Il n'a **pas** été cassé/simplifié à l'aveugle : il conserve les stages réellement exécutables.

```groovy
pipeline {
    agent any

    parameters {
        booleanParam(name: 'PUSH_DOCKERHUB', defaultValue: true, description: 'Pousser l image sur Docker Hub (credential: dockerhub-creds)')
        booleanParam(name: 'DEPLOY_AWS', defaultValue: false, description: 'Deployer sur AWS EKS (Kubernetes) + monitoring. Necessite creds AWS Academy.')
        string(name: 'DOCKER_IMAGE', defaultValue: 'maisaguizani/student-management', description: 'Nom de l image Docker Hub')
        string(name: 'AWS_REGION', defaultValue: 'us-east-1', description: 'Region AWS (AWS Academy = us-east-1)')
        string(name: 'EKS_CLUSTER_NAME', defaultValue: 'student-eks', description: 'Nom du cluster EKS (doit exister, cree via Terraform)')
        string(name: 'DB_URL', defaultValue: 'jdbc:mysql://host.docker.internal:3306/studentdb?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true', description: 'JDBC URL utilisee pendant les tests Maven (stage local)')
    }

    environment {
        PATH               = "/var/jenkins_home/bin:${env.PATH}"
        SONAR_HOST_URL     = 'http://devops-sonarqube:9000'
        NEXUS_URL          = 'http://devops-nexus:8081'
        APP_PORT           = '8089'
        DOCKER_IMAGE       = "${params.DOCKER_IMAGE}"
        AWS_REGION         = "${params.AWS_REGION}"
        AWS_DEFAULT_REGION = "${params.AWS_REGION}"
        EKS_CLUSTER_NAME   = "${params.EKS_CLUSTER_NAME}"
        DB_URL             = "${params.DB_URL}"
    }

    stages {
        stage('Checkout') {
            steps {
                script {
                    try {
                        checkout scm
                    } catch (err) {
                        echo "checkout scm unavailable (inline pipeline) - falling back to git checkout"
                        checkout([
                            $class: 'GitSCM',
                            branches: [[name: '*/feature/student-management']],
                            userRemoteConfigs: [[url: 'https://github.com/Gurlpwr/student-management.git']]
                        ])
                    }
                }
            }
        }

        stage('Build & Test (JDK 17 / Maven)') {
            steps {
                sh '''
                    set -e
                    mvn -B clean package -Dspring.datasource.url="${DB_URL}"
                '''
            }
            post {
                always {
                    junit allowEmptyResults: true, testResults: '**/target/surefire-reports/*.xml'
                    jacoco execPattern: '**/target/jacoco.exec', classPattern: '**/target/classes', sourcePattern: '**/src/main/java'
                    archiveArtifacts artifacts: 'target/site/jacoco/**,target/*.jar', allowEmptyArchive: true
                }
            }
        }

        stage('SonarQube Analysis') {
            steps {
                withCredentials([string(credentialsId: 'sonar-token', variable: 'SONAR_TOKEN')]) {
                    sh '''
                        set -e
                        mvn -B sonar:sonar \
                          -Dsonar.host.url=${SONAR_HOST_URL} \
                          -Dsonar.token=${SONAR_TOKEN}
                    '''
                }
            }
        }

        stage('Deploy to Nexus') {
            steps {
                withCredentials([usernamePassword(
                    credentialsId: 'nexus-creds',
                    usernameVariable: 'NEXUS_USERNAME',
                    passwordVariable: 'NEXUS_PASSWORD'
                )]) {
                    sh '''
                        set -e
                        SETTINGS_FILE="settings.xml"
                        if [ ! -f "$SETTINGS_FILE" ]; then
                            SETTINGS_FILE="/var/jenkins_home/maven-settings.xml"
                        fi
                        mvn -B deploy -s "$SETTINGS_FILE" -DskipTests \
                          -DaltSnapshotDeploymentRepository=nexus-snapshots::http://devops-nexus:8081/repository/maven-snapshots/ \
                          -DaltReleaseDeploymentRepository=nexus-releases::http://devops-nexus:8081/repository/maven-releases/
                    '''
                }
            }
        }

        stage('Build Docker Image') {
            steps {
                sh '''
                    set -e
                    docker build -t "${DOCKER_IMAGE}:${BUILD_NUMBER}" .
                    docker tag "${DOCKER_IMAGE}:${BUILD_NUMBER}" "${DOCKER_IMAGE}:latest"
                '''
            }
        }

        stage('Push to Docker Hub') {
            when {
                expression { return params.PUSH_DOCKERHUB == true }
            }
            steps {
                withCredentials([usernamePassword(
                    credentialsId: 'dockerhub-creds',
                    usernameVariable: 'DOCKER_USER',
                    passwordVariable: 'DOCKER_PASS'
                )]) {
                    sh '''
                        set -e
                        echo "$DOCKER_PASS" | docker login -u "$DOCKER_USER" --password-stdin
                        docker push "${DOCKER_IMAGE}:${BUILD_NUMBER}"
                        docker push "${DOCKER_IMAGE}:latest"
                        docker logout
                    '''
                }
            }
        }

        stage('Deploy to AWS (EKS)') {
            when {
                expression { return params.DEPLOY_AWS == true }
            }
            steps {
                // AWS Academy Learner Lab : creds TEMPORAIRES (access key + secret + session token)
                // 3 credentials Jenkins "Secret text" : aws-access-key-id / aws-secret-access-key / aws-session-token
                withCredentials([
                    string(credentialsId: 'aws-access-key-id', variable: 'AWS_ACCESS_KEY_ID'),
                    string(credentialsId: 'aws-secret-access-key', variable: 'AWS_SECRET_ACCESS_KEY'),
                    string(credentialsId: 'aws-session-token', variable: 'AWS_SESSION_TOKEN')
                ]) {
                    sh '''
                        set -e
                        export AWS_DEFAULT_REGION="${AWS_REGION}"
                        export PATH="$HOME/bin:/var/jenkins_home/bin:$PATH"
                        if ! command -v aws >/dev/null 2>&1; then
                          mkdir -p "$HOME/bin" /tmp/awscli
                          curl -sSL "https://awscli.amazonaws.com/awscli-exe-linux-x86_64.zip" -o /tmp/awscliv2.zip
                          rm -rf /tmp/aws && unzip -q -o /tmp/awscliv2.zip -d /tmp
                          /tmp/aws/install --install-dir "$HOME/.aws-cli" --bin-dir "$HOME/bin" --update
                        fi
                        if ! command -v kubectl >/dev/null 2>&1; then
                          mkdir -p "$HOME/bin"
                          curl -sSLo "$HOME/bin/kubectl" "https://dl.k8s.io/release/$(curl -sSL https://dl.k8s.io/release/stable.txt)/bin/linux/amd64/kubectl"
                          chmod +x "$HOME/bin/kubectl"
                        fi
                        aws --version
                        kubectl version --client
                        aws sts get-caller-identity
                        if [ -z "${EKS_CLUSTER_NAME}" ]; then
                            echo "EKS_CLUSTER_NAME is empty: skipping kubectl deploy."
                            exit 0
                        fi
                        aws eks update-kubeconfig --name "${EKS_CLUSTER_NAME}" --region "${AWS_REGION}"
                        kubectl get nodes -o wide || true
                        kubectl apply -f k8s/mysql-secret.yaml
                        kubectl apply -f k8s/mysql-deployment.yaml
                        kubectl apply -f k8s/mysql-service.yaml
                        kubectl rollout status deployment/mysql --timeout=300s || true
                        kubectl apply -f k8s/deployment.yaml
                        kubectl apply -f k8s/service.yaml
                        kubectl set image deployment/student-management student-management="${DOCKER_IMAGE}:${BUILD_NUMBER}" --record=false || true
                        kubectl rollout status deployment/student-management --timeout=300s
                        kubectl apply -f k8s/monitoring/namespace.yaml
                        kubectl apply -f k8s/monitoring/prometheus-rbac.yaml
                        kubectl apply -f k8s/monitoring/prometheus-config.yaml
                        kubectl apply -f k8s/monitoring/prometheus-deployment.yaml
                        kubectl apply -f k8s/monitoring/prometheus-service.yaml
                        kubectl apply -f k8s/monitoring/grafana-datasource.yaml
                        kubectl apply -f k8s/monitoring/grafana-deployment.yaml
                        kubectl apply -f k8s/monitoring/grafana-service.yaml
                        kubectl rollout status deployment/prometheus -n monitoring --timeout=300s || true
                        kubectl rollout status deployment/grafana -n monitoring --timeout=300s || true
                        kubectl get svc -o wide
                        kubectl get svc -n monitoring -o wide
                        kubectl get pods -A -o wide
                    '''
                }
            }
        }
    }

    post {
        always {
            cleanWs()
        }
    }
}
```

### Rôle de chaque stage (à expliquer au prof)
| Stage | Rôle | Preuve |
|---|---|---|
| `Checkout` | récupère le code GitHub | build #16 |
| `Build & Test` | `mvn clean package` + tests JUnit/Mockito + JaCoCo | 20 tests, BUILD SUCCESS |
| `SonarQube Analysis` | analyse qualité | stage passé build #16 |
| `Deploy to Nexus` | publie l'artefact Maven | stage passé build #16 |
| `Build Docker Image` | construit `student-management:<build>` | image `:16` |
| `Push to Docker Hub` | pousse `:16` + `:latest` | digest `73063d71…` |
| `Deploy to AWS (EKS)` | `aws eks update-kubeconfig` + `kubectl apply` | **build #18 : deploy réel OK** |

---

## 3) Code final

### `StudentDTO`
```java
package tn.esprit.studentmanagement.dto;

import java.time.LocalDate;

public record StudentDTO(
        Long idStudent,
        String firstName,
        String lastName,
        String email,
        String phone,
        LocalDate dateOfBirth,
        String address,
        Long departmentId
) {
}
```

### `StudentMapper`
```java
package tn.esprit.studentmanagement.mapper;

import org.springframework.stereotype.Component;
import tn.esprit.studentmanagement.dto.StudentDTO;
import tn.esprit.studentmanagement.entities.Department;
import tn.esprit.studentmanagement.entities.Student;

@Component
public class StudentMapper {

    public StudentDTO toDTO(Student student) {
        if (student == null) return null;
        Long departmentId = (student.getDepartment() != null)
                ? student.getDepartment().getIdDepartment() : null;
        return new StudentDTO(
                student.getIdStudent(),
                student.getFirstName(),
                student.getLastName(),
                student.getEmail(),
                student.getPhone(),
                student.getDateOfBirth(),
                student.getAddress(),
                departmentId
        );
    }

    public Student toEntity(StudentDTO dto) {
        if (dto == null) return null;
        Student student = new Student();
        applyFields(dto, student);
        return student;
    }

    public void updateEntity(StudentDTO dto, Student student) {
        if (dto == null || student == null) return;
        applyFields(dto, student);
    }

    private void applyFields(StudentDTO dto, Student student) {
        student.setFirstName(dto.firstName());
        student.setLastName(dto.lastName());
        student.setEmail(dto.email());
        student.setPhone(dto.phone());
        student.setDateOfBirth(dto.dateOfBirth());
        student.setAddress(dto.address());

        if (dto.departmentId() != null) {
            Department department = new Department();
            department.setIdDepartment(dto.departmentId());
            student.setDepartment(department);
        } else {
            student.setDepartment(null);
        }
    }
}
```

### `StudentController` (extrait)
```java
@RestController
@RequestMapping("/students")
@CrossOrigin(origins = "http://localhost:4200")
@AllArgsConstructor
public class StudentController {
    private static final Logger logger = LogManager.getLogger(StudentController.class);
    private final IStudentService studentService;
    private final StudentMapper studentMapper;

    @GetMapping("/getAllStudents")
    public List<StudentDTO> getAllStudents() {
        return studentService.getAllStudents().stream().map(studentMapper::toDTO).toList();
    }

    @GetMapping("/getStudent/{id}")
    public StudentDTO getStudent(@PathVariable Long id) {
        return studentMapper.toDTO(studentService.getStudentById(id));
    }

    @PostMapping("/createStudent")
    public StudentDTO createStudent(@RequestBody StudentDTO studentDTO) {
        Student saved = studentService.saveStudent(studentMapper.toEntity(studentDTO));
        return studentMapper.toDTO(saved);
    }

    @PutMapping("/updateStudent")
    public StudentDTO updateStudent(@RequestBody StudentDTO studentDTO) {
        Student existing = (studentDTO.idStudent() != null)
                ? studentService.getStudentById(studentDTO.idStudent()) : null;
        if (existing != null) {
            studentMapper.updateEntity(studentDTO, existing);
            return studentMapper.toDTO(studentService.saveStudent(existing));
        }
        return studentMapper.toDTO(studentService.saveStudent(studentMapper.toEntity(studentDTO)));
    }

    @DeleteMapping("/deleteStudent/{id}")
    public void deleteStudent(@PathVariable Long id) {
        studentService.deleteStudent(id);
    }
}
```

---

## 4) Tests ajoutés / corrigés

| Test | Type | Contenu | Résultat |
|---|---|---|---|
| `StudentServiceMockitoTest` | unitaire Mockito | getAll / getById / save / delete | 5 PASS |
| `StudentMapperTest` | unitaire | `toDTO`, `toEntity`, `updateEntity`, null, `departmentId` | 5 PASS |
| `StudentControllerTest` | `@WebMvcTest` + MockMvc | GET all, GET one, POST, PUT, DELETE | 5 PASS |
| `StudentIntegrationTest` | `@SpringBootTest(RANDOM_PORT)` | CRUD HTTP réel (MySQL) | 1 PASS |
| `StudentServiceSpringBootTest` | intégration Spring | service + repository réels | 3 PASS |
| `StudentManagementApplicationTests` | contexte | `contextLoads` | 1 PASS |

**Total : 20 tests, 0 échec** (`mvn clean test`), et **20 tests verts aussi dans Jenkins build #16**.

---

## 5) Commandes exactes

```powershell
cd "C:\Users\MSI\Downloads\Projets Spring-20261129T150057Z-1-001\student-management\student-management"

# Tests
mvn clean test

# Package + exécution
mvn -DskipTests package
java -jar target\student-management-0.0.1-SNAPSHOT.jar
# ou : mvn spring-boot:run

# Swagger
# http://localhost:8089/student/swagger-ui/index.html
# API
# http://localhost:8089/student/students/getAllStudents
```

Prérequis : MySQL `studentdb` accessible sur `localhost:3306` (conteneur `student-mysql`).

---

## 6) Webhook GitHub — configuration + test réel

### Configuration
1. Jenkins doit être joignable publiquement (local) :
   ```powershell
   ngrok http 8080
   # ou, sans compte : cloudflared tunnel --url http://localhost:8080
   ```
2. Job Jenkins `student-management` : trigger **GitHub hook trigger for GITScm polling** (ajouté, `githubPush()`).
3. GitHub → repo → Settings → Webhooks → Add webhook :
   - Payload URL : `https://<URL_PUBLIQUE>/github-webhook/`
   - Content type : `application/json`
   - Event : **Just the push event**
   - Active : oui

### Tests réels effectués (et non simulés)

**Test 1 — premier cycle**
- Tunnel public temporaire Cloudflare vers Jenkins.
- Webhook temporaire créé sur `Gurlpwr/student-management`.
- **Vrai `git push`** du commit `596209d`.
- Jenkins a démarré automatiquement le **build #16** :
  - Cause : `Started by GitHub push by maissaguizani53-star`
  - Résultat : **SUCCESS** (283 s)
  - 20 tests verts, image poussée (`:16`, `:latest`).
- Nettoyage : webhook temporaire supprimé, tunnel arrêté.

**Test 2 — après arrêt/redémarrage complet de la stack (`docker compose down` puis `up -d`, volumes conservés)**
- Jenkins, SonarQube, Nexus et MySQL vérifiés `UP` avant le test.
- Nouveau tunnel Cloudflare + nouveau webhook temporaire.
- **Vrai `git push`** du commit `2a0ee0a`.
- **Build #17 : SUCCESS** (355 s), cause `Started by GitHub push by maissaguizani53-star`.
- Puis **build #18 lancé avec `DEPLOY_AWS=true` : SUCCESS** (486 s) :
  - `aws eks update-kubeconfig` OK, 2 nœuds `Ready`,
  - `deployment/student-management` mis à jour vers l'image `:18`, rollout terminé,
  - 20 tests verts, image `:18` + `:latest` poussée.
- Vérification HTTP sur l'ELB EKS : Swagger `200`, CRUD `create/get/update/delete` OK avec le JSON DTO.
- Nettoyage : webhook temporaire supprimé, tunnel arrêté.

> Les conteneurs Jenkins/Sonar/Nexus/MySQL restent **démarrés** après le test (prêts pour la démo).

> Statut : **webhook réellement validé lors du test**. Il n'est pas permanent : il faut relancer un tunnel et repointer le webhook pour la démo.

---

## 7) Tester le pipeline de bout en bout

1. Modifier un fichier Java.
2. `git add . ; git commit -m "demo pipeline" ; git push`
3. Le webhook déclenche Jenkins automatiquement.
4. Observer les stages : Checkout → Build & Test → Sonar → Nexus → Docker Build → Docker Push → (Deploy).
5. Vérifier `mvn` compile et que les 20 tests passent.
6. Vérifier l'image sur Docker Hub.
7. Vérifier le déploiement si `DEPLOY_AWS=true`.

### Échec contrôlé
- Test temporaire `assertEquals(1, 2)` → `mvn test` = **BUILD FAILURE** (démontré, puis test supprimé).
- Côté Jenkins, un stage `sh` avec `set -e` s'arrête au premier code retour non nul ; le build #14 (MySQL arrêté) est une preuve réelle d'arrêt du pipeline.

---

## 8) Schéma simplifié

```text
[Client / Swagger]
        |
        v
  StudentController  (StudentDTO in/out)
        |
        v
   StudentDTO  <-->  StudentMapper  <-->  Student (Entity JPA)
                        |
                        v
                   StudentService  (logique metier)
                        |
                        v
                 StudentRepository (Spring Data JPA)
                        |
                        v
                      MySQL

CI/CD : git push -> GitHub -> Webhook -> Jenkins (/github-webhook/)
Stages : Checkout -> Build & Test -> Sonar -> Nexus -> Docker Build -> Docker Hub -> (Deploy)
```

---

## 9) Erreurs rencontrées et solutions

| Erreur | Cause | Solution |
|---|---|---|
| Repo sans entité `Bloc` | projet `student-management` | mapping Bloc → Student (module équivalent) |
| `StudentController` exposait l'entité JPA | pas de DTO | ajout DTO + Mapper, controller adapté |
| `@MockBean` déprécié (Spring Boot 3.5) | nouvelle API de test | `@MockitoBean` |
| Tests d'intégration dépendants de MySQL | datasource locale | MySQL `student-mysql` démarré + `DB_URL` en CI |
| Creds AWS expirés (ancienne session) | session Learner Lab | creds mis à jour ; build #18 a déployé sur EKS avec succès |
| Webhook pointant vers ngrok mort | anciennes sessions | tunnel neuf + webhook temporaire recréé pour le test |

---

## 10) Tableau de statut

| Fonctionnalité | Statut | Preuve |
|---|---|---|
| DTO (record, champs réels) | **OK** | `StudentDTO.java` |
| Mapper `toDTO`/`toEntity`/`updateEntity` | **OK** | `StudentMapper.java` + 5 tests |
| Controller REST en DTO, routes conservées | **OK** | `StudentController.java` + MockMvc |
| Service/Repository non dupliqués | **OK** | inchangés |
| Tests unitaires Mockito | **OK** | 5 PASS |
| Tests mapper | **OK** | 5 PASS |
| Tests controller | **OK** | 5 PASS |
| Test intégration CRUD réel | **OK** | 1 PASS |
| `mvn clean test` | **OK** | **20 tests, 0 échec** |
| CRUD HTTP réel (create/get/update/delete) | **OK** | réponses JSON vérifiées |
| Swagger / OpenAPI | **OK** | HTTP 200 |
| Jenkinsfile réellement exécutable | **OK** | build #16 SUCCESS |
| Webhook GitHub → Jenkins | **OK (testé)** | build #16 déclenché par push |
| Docker build + push | **OK** | `:16` + `:latest` |
| Sonar / Nexus | **OK** | stages passés build #16 |
| Deploy EKS avec le nouveau code | **OK** | build #18 : rollout `student-management:18` + CRUD EKS vérifié |
| Échec contrôlé | **OK (local)** | `BUILD FAILURE` démontré |

---

## 11) Préparation soutenance (explication + question possible)

| Composant | Explication simple | Exemple dans le code | Question possible du prof |
|---|---|---|---|
| **DTO** | objet qui définit le contrat REST, séparé de la base | `StudentDTO` (record) | « Pourquoi ne pas renvoyer l'entité ? » → couplage DB/API, cycles JSON, sécurité |
| **Entity** | classe JPA mappée à une table | `Student` (`@Entity`) | « Que se passe-t-il si on expose `enrollments` ? » → chargement lazy/cycles |
| **Mapper** | convertit Entity ↔ DTO | `StudentMapper.toDTO` | « Que se passe-t-il si un champ est oublié ? » → perdu ; d'où `StudentMapperTest` |
| **Controller** | reçoit HTTP, appelle le service | `StudentController.createStudent` | « Rôle du controller vs service ? » → HTTP vs métier |
| **Service** | logique métier | `StudentService.saveStudent` | « Pourquoi mock le repository ? » → tester sans DB |
| **Repository** | accès données Spring Data | `StudentRepository extends JpaRepository` | « Qui génère les requêtes ? » → Spring Data |
| **Webhook** | GitHub prévient Jenkins à chaque push | `/github-webhook/` | « Est-ce une étape Maven ? » → non, c'est un déclencheur |
| **Jenkinsfile** | décrit le pipeline | stages Checkout→Build→Test→… | « Où sont les credentials ? » → Jenkins Credentials, jamais dans le code |
| **Mockito** | simule les dépendances | `when(repo.save(...)).thenReturn(...)` | « Unitaire vs intégration ? » → mock vs contexte réel |
| **Chaîne CI/CD** | GitHub → Jenkins → Maven → Docker | build #16 | « Que se passe-t-il si un test échoue ? » → stage Test échoue, pipeline stop |

### Cheminement d'une requête REST
`POST /student/students/createStudent` (JSON)
→ `StudentController.createStudent(StudentDTO)`
→ `StudentMapper.toEntity(dto)`
→ `StudentService.saveStudent(entity)`
→ `StudentRepository.save(entity)` → MySQL
→ `StudentMapper.toDTO(saved)` → JSON de réponse.

---

## 12) Déploiement EKS — état actuel (vérifié)

- Cluster `student-eks` (us-east-1) : **2 nœuds `Ready`**.
- Build **#18** (avec `DEPLOY_AWS=true`) : **SUCCESS** (486 s).
  - `deployment.apps/student-management` mis à jour vers l'image `maisaguizani/student-management:18`
  - `deployment "student-management" successfully rolled out`
  - Pod : `student-management-69b9f664dc-m6cxv  1/1 Running`
  - Image `:18` **et** `:latest` poussées sur Docker Hub.
- Service exposé : `student-management-service` (LoadBalancer)
  `http://ab0bde00e17a84b6dba6307ad2072033-938045825.us-east-1.elb.amazonaws.com/student`
- Vérifié en HTTP sur EKS : Swagger `200`, CRUD réel `create → get → update → delete` OK (JSON DTO).
- Autres services du cluster : `mysql` (ClusterIP), `prometheus` et `grafana` (LoadBalancer, namespace `monitoring`).
