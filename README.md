# Student Management   maissa
## Test du pipeline déclenché automatiquement
Application **Spring Boot 3.5.5 / Java 17 / Maven** de gestion des étudiants
(architecture : `StudentController → StudentDTO → StudentMapper → StudentService → StudentRepository → MySQL`).

## Lancer l'application en local

```powershell
cd "C:\Users\MSI\Downloads\Projets Spring-20261129T150057Z-1-001\student-management\student-management"

# MySQL requis (ex. conteneur student-mysql)
docker run -d --name student-mysql -p 3306:3306 `
  -e MYSQL_DATABASE=studentdb -e MYSQL_ALLOW_EMPTY_PASSWORD=yes mysql:8

mvn spring-boot:run
```

API de base : `http://localhost:8089/student`
Swagger : `http://localhost:8089/student/swagger-ui/index.html`

## Tests

```powershell
mvn clean test        # 20 tests JUnit / Mockito / intégration
```

## API principales (module Student)

Base `http://localhost:8089/student/students`

| Méthode | Route | Corps |
|---|---|---|
| GET | `/getAllStudents` | — |
| GET | `/getStudent/{id}` | — |
| POST | `/createStudent` | `StudentDTO` |
| PUT | `/updateStudent` | `StudentDTO` (+ `idStudent`) |
| DELETE | `/deleteStudent/{id}` | — |

```json
{
  "firstName": "Amine",
  "lastName": "Ben Ali",
  "email": "amine@example.com",
  "phone": "01234567",
  "dateOfBirth": "2000-01-01",
  "address": "Tunis",
  "departmentId": null
}
```

Autres controllers : `DepartmentController`, `EnrollmentController`.

## CI/CD

**GitHub → Webhook `/github-webhook/` → Jenkins**, pipeline **Jenkinsfile** (Pipeline from SCM, branche `feature/student-management`).

```text
Checkout → Build & Test (Maven + JUnit + JaCoCo) → SonarQube → Deploy to Nexus
→ Build Docker Image → Push to Docker Hub → Deploy to AWS (EKS) [si DEPLOY_AWS=true]
```

- Image Docker Hub : `maisaguizani/student-management`
- Job Jenkins local : `http://localhost:8080/job/student-management`

**Runbook de soutenance complet : [DEMO-SOUTENANCE.md](DEMO-SOUTENANCE.md)**
**Rapport mission : [MISSION-BLOC-ADAPTEE-STUDENT.md](MISSION-BLOC-ADAPTEE-STUDENT.md)**

### Démarrer la stack locale

```powershell
docker compose up -d      # Jenkins :8080, SonarQube :9000, Nexus :8081
```## Démonstration CI/CD — déclenchement automatique du pipeline

## Démonstration CI/CD — déclenchement automatique du pipeline
