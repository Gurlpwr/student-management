pipeline {
    agent any

    tools {
        maven 'Maven3'
    }

    environment {
        SONAR_HOST_URL = 'http://sonarqube:9000'
        NEXUS_URL      = 'http://nexus:8081/repository/student-management-snapshots/'
        DOCKER_IMAGE   = 'hajerbgh/student-management'
    }

    stages {
        stage('Checkout Git') {
            steps {
                git branch: 'departement', url: 'https://github.com/WitchYas/student-management.git'
            }
        }

        stage('Build & Tests (JUnit)') {
            steps {
                sh 'mvn clean test -Dtest=DepartmentServiceTest,DepartmentServiceIntegrationTest'
            }
        }

        stage('SonarQube Analysis') {
            steps {
                withCredentials([string(credentialsId: 'sonar-token', variable: 'SONAR_TOKEN')]) {
                    sh """
                        mvn sonar:sonar \
                          -Dsonar.projectKey=student-management \
                          -Dsonar.host.url=${SONAR_HOST_URL} \
                          -Dsonar.token=${SONAR_TOKEN}
                    """
                }
            }
        }

        stage('Deploy to Nexus') {
            steps {
                sh """
                    mvn deploy -DskipTests \
                      -DaltSnapshotDeploymentRepository=nexus-snapshots::default::${NEXUS_URL}
                """
            }
        }

        stage('Docker Build & Push') {
            steps {
                withCredentials([usernamePassword(credentialsId: 'dockerhub-creds', usernameVariable: 'DOCKER_USER', passwordVariable: 'DOCKER_PASS')]) {
                    sh """
                        echo ${DOCKER_PASS} | docker login -u ${DOCKER_USER} --password-stdin
                        docker build -t ${DOCKER_IMAGE}:latest .
                        docker push ${DOCKER_IMAGE}:latest
                    """
                }
            }
        }
    }

    post {
        success {
            echo 'Pipeline DevOps terminé avec succès !'
        }
        failure {
            echo 'Échec du pipeline DevOps.'
        }
    }
}
