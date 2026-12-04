pipeline {
    agent any

    options {
        timestamps()
    }

    environment {
        DOCKER_IMAGE = 'nourbenibrahim/student-management'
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

        stage('Build et push Docker Hub') {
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
    }

    post {
        always {
            junit testResults: 'target/surefire-reports/*.xml', allowEmptyResults: true
            archiveArtifacts artifacts: 'target/*.jar', allowEmptyArchive: true, fingerprint: true
        }
    }
}