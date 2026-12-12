def withAwsCredentials(Closure body) {
    withCredentials([
        string(credentialsId: 'aws-access-key', variable: 'AWS_ACCESS_KEY_ID'),
        string(credentialsId: 'aws-secret-key', variable: 'AWS_SECRET_ACCESS_KEY'),
        string(credentialsId: 'aws-session-token', variable: 'AWS_SESSION_TOKEN')
    ]) {
        body()
    }
}

pipeline {
    agent any

    options {
        timestamps()
    }

    triggers {
        githubPush()
    }

    parameters {
        booleanParam(
            name: 'DEPLOY_TO_EKS',
            defaultValue: false,
            description: 'Deploy the built image to the configured EKS cluster.'
        )
    }

    environment {
        DOCKER_IMAGE   = 'nourbenibrahim/student-management'
        FRONTEND_IMAGE = 'nourbenibrahim/student-management-frontend'
        AWS_REGION     = 'us-east-1'
        EKS_CLUSTER    = 'student-management-eks'
        NOTIFY_EMAIL   = 'benbrahimn55@gmail.com'
    }

    stages {
        stage('Checkout') {
            steps {
                checkout scm
            }
        }

        stage('Tests et package') {
            steps {
                withCredentials([string(
                    credentialsId: 'mysql-root-password',
                    variable: 'MYSQL_PASSWORD'
                )]) {
                    bat '''
@echo off
set "SPRING_DATASOURCE_URL=jdbc:mysql://localhost:3307/studentdb?createDatabaseIfNotExist=true"
set "SPRING_DATASOURCE_USERNAME=root"
set "SPRING_DATASOURCE_PASSWORD=%MYSQL_PASSWORD%"
call mvnw.cmd -B clean verify
'''
                }
            }
        }

        stage('Analyse SonarQube') {
            steps {
                withSonarQubeEnv('SonarQube') {
                    bat 'call mvnw.cmd -B org.sonarsource.scanner.maven:sonar-maven-plugin:5.0.0.4389:sonar -Dsonar.projectKey=student-management'
                }
            }
        }

        stage('Publication Nexus') {
            steps {
                withCredentials([file(
                    credentialsId: 'nexus-settings',
                    variable: 'MAVEN_SETTINGS'
                )]) {
                    bat 'call mvnw.cmd -B -s "%MAVEN_SETTINGS%" deploy -DskipTests'
                }
            }
        }

        stage('Backend Docker Build & Push') {
            steps {
                withCredentials([usernamePassword(
                    credentialsId: 'dockerhub-pat',
                    usernameVariable: 'DOCKERHUB_USER',
                    passwordVariable: 'DOCKERHUB_TOKEN'
                )]) {
                    bat '''
@echo off
echo %DOCKERHUB_TOKEN%| docker login --username %DOCKERHUB_USER% --password-stdin
if errorlevel 1 exit /b 1
docker build -t %DOCKER_IMAGE%:enrollment-v1 -t %DOCKER_IMAGE%:build-%BUILD_NUMBER% .
if errorlevel 1 exit /b 1
docker push %DOCKER_IMAGE%:enrollment-v1
if errorlevel 1 exit /b 1
docker push %DOCKER_IMAGE%:build-%BUILD_NUMBER%
if errorlevel 1 exit /b 1
'''
                }
            }
        }

        stage('Frontend Docker Build & Push') {
            steps {
                withCredentials([usernamePassword(
                    credentialsId: 'dockerhub-pat',
                    usernameVariable: 'DOCKERHUB_USER',
                    passwordVariable: 'DOCKERHUB_TOKEN'
                )]) {
                    bat '''
@echo off
echo %DOCKERHUB_TOKEN%| docker login --username %DOCKERHUB_USER% --password-stdin
if errorlevel 1 exit /b 1
docker build -f frontend\\Dockerfile.frontend -t %FRONTEND_IMAGE%:enrollment-v1 -t %FRONTEND_IMAGE%:build-%BUILD_NUMBER% frontend
if errorlevel 1 exit /b 1
docker push %FRONTEND_IMAGE%:enrollment-v1
if errorlevel 1 exit /b 1
docker push %FRONTEND_IMAGE%:build-%BUILD_NUMBER%
if errorlevel 1 exit /b 1
'''
                }
            }
        }

        stage('AWS & Terraform Check') {
            when {
                expression { params.DEPLOY_TO_EKS }
            }
            steps {
                withAwsCredentials {
                    bat '''
@echo off
set "AWS_DEFAULT_REGION=%AWS_REGION%"
aws sts get-caller-identity >NUL
if errorlevel 1 exit /b 1
terraform -chdir=terraform init -input=false
if errorlevel 1 exit /b 1
terraform -chdir=terraform validate
if errorlevel 1 exit /b 1
aws eks describe-cluster --name %EKS_CLUSTER% --query "cluster.status" --output text
if errorlevel 1 exit /b 1
'''
                }
            }
        }

        stage('Deploy MySQL & App (EKS)') {
            when {
                expression { params.DEPLOY_TO_EKS }
            }
            steps {
                withAwsCredentials {
                    bat '''
@echo off
set "AWS_DEFAULT_REGION=%AWS_REGION%"
set "KUBECONFIG=%WORKSPACE%\\.kube\\config-%BUILD_NUMBER%"
if not exist "%WORKSPACE%\\.kube" mkdir "%WORKSPACE%\\.kube"
aws eks update-kubeconfig --region %AWS_REGION% --name %EKS_CLUSTER%
if errorlevel 1 exit /b 1
kubectl get nodes
if errorlevel 1 exit /b 1
kubectl get secret mysql-secret >NUL
if errorlevel 1 (
  echo Required Kubernetes secret mysql-secret is missing from the cluster.
  exit /b 1
)
kubectl apply -f k8s\\mysql.yaml
if errorlevel 1 exit /b 1
kubectl rollout status deployment/mysql --timeout=300s
if errorlevel 1 exit /b 1
kubectl apply -f k8s\\student-management.yaml
if errorlevel 1 exit /b 1
kubectl set image deployment/student-management student-management=%DOCKER_IMAGE%:build-%BUILD_NUMBER%
if errorlevel 1 exit /b 1
kubectl rollout status deployment/student-management --timeout=300s
if errorlevel 1 exit /b 1
'''
                }
            }
        }

        stage('Deploy Monitoring (Prometheus & Grafana)') {
            when {
                expression { params.DEPLOY_TO_EKS }
            }
            steps {
                withAwsCredentials {
                    bat '''
@echo off
set "AWS_DEFAULT_REGION=%AWS_REGION%"
set "KUBECONFIG=%WORKSPACE%\\.kube\\config-%BUILD_NUMBER%"
aws eks update-kubeconfig --region %AWS_REGION% --name %EKS_CLUSTER%
if errorlevel 1 exit /b 1
kubectl apply -f k8s\\prometheus.yaml
if errorlevel 1 exit /b 1
kubectl rollout status deployment/prometheus --timeout=300s
if errorlevel 1 exit /b 1
kubectl apply -f k8s\\grafana.yaml
if errorlevel 1 exit /b 1
kubectl rollout status deployment/grafana --timeout=300s
if errorlevel 1 exit /b 1
'''
                }
            }
        }

        stage('Deploy Frontend (Angular)') {
            when {
                expression { params.DEPLOY_TO_EKS }
            }
            steps {
                withAwsCredentials {
                    bat '''
@echo off
set "AWS_DEFAULT_REGION=%AWS_REGION%"
set "KUBECONFIG=%WORKSPACE%\\.kube\\config-%BUILD_NUMBER%"
aws eks update-kubeconfig --region %AWS_REGION% --name %EKS_CLUSTER%
if errorlevel 1 exit /b 1
kubectl apply -f k8s\\frontend-nginx-config.yaml
if errorlevel 1 exit /b 1
kubectl apply -f k8s\\frontend.yaml
if errorlevel 1 exit /b 1
kubectl set image deployment/student-management-frontend frontend=%FRONTEND_IMAGE%:build-%BUILD_NUMBER%
if errorlevel 1 exit /b 1
kubectl rollout status deployment/student-management-frontend --timeout=300s
if errorlevel 1 exit /b 1
kubectl get pods,services,endpoints
del "%KUBECONFIG%" 2>NUL
'''
                }
            }
        }
    }

    post {
        always {
            junit testResults: 'target/surefire-reports/*.xml', allowEmptyResults: true
            archiveArtifacts artifacts: 'target/*.jar', allowEmptyArchive: true, fingerprint: true
        }
        success {
            emailext(
                to: "${env.NOTIFY_EMAIL}",
                subject: "SUCCESS: ${env.JOB_NAME} #${env.BUILD_NUMBER}",
                body: """<p>Pipeline <b>${env.JOB_NAME} #${env.BUILD_NUMBER}</b> succeeded.</p>
                         <p>Build URL: <a href="${env.BUILD_URL}">${env.BUILD_URL}</a></p>""",
                mimeType: 'text/html'
            )
        }
        failure {
            emailext(
                to: "${env.NOTIFY_EMAIL}",
                subject: "FAILURE: ${env.JOB_NAME} #${env.BUILD_NUMBER}",
                body: """<p>Pipeline <b>${env.JOB_NAME} #${env.BUILD_NUMBER}</b> failed.</p>
                         <p>Check console output: <a href="${env.BUILD_URL}console">${env.BUILD_URL}console</a></p>""",
                mimeType: 'text/html',
                attachLog: true
            )
        }
    }
}
