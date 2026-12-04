pipeline {
    agent any

    parameters {
        booleanParam(name: 'PUSH_DOCKERHUB', defaultValue: true, description: 'Pousser l image sur Docker Hub (necessite credential dockerhub-creds)')
        booleanParam(name: 'DEPLOY_AWS', defaultValue: false, description: 'Activer le deploiement sur AWS (necessite validation)')
        string(name: 'DOCKER_IMAGE', defaultValue: 'maisaguizani/student-management', description: 'Nom de l image Docker Hub')
    }

    environment {
        PATH           = "/var/jenkins_home/bin:${env.PATH}"
        SONAR_HOST_URL = 'http://devops-sonarqube:9000'
        NEXUS_URL      = 'http://devops-nexus:8081'
        APP_PORT       = '8089'
        DB_URL         = 'jdbc:mysql://host.docker.internal:3306/studentdb?createDatabaseIfNotExist=true'
    }

    stages {
        stage('Checkout GitHub') {
            steps {
                checkout scm
            }
        }

        stage('Build & Test (JDK 17 / Maven)') {
            steps {
                sh 'mvn -B clean package -Dspring.datasource.url="${DB_URL}"'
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
                sh """
                    docker build -t ${params.DOCKER_IMAGE}:${env.BUILD_NUMBER} -t ${params.DOCKER_IMAGE}:latest .
                """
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
                        echo "$DOCKER_PASS" | docker login -u "$DOCKER_USER" --password-stdin
                        docker push ${DOCKER_IMAGE}:${BUILD_NUMBER}
                        docker push ${DOCKER_IMAGE}:latest
                        docker logout
                    '''
                }
            }
        }

        stage('Deploy to AWS') {
            when {
                expression { return params.DEPLOY_AWS == true }
            }
            steps {
                withCredentials([[
                    $class: 'AmazonWebServicesCredentialsBinding',
                    credentialsId: 'aws-creds',
                    accessKeyVariable: 'AWS_ACCESS_KEY_ID',
                    secretKeyVariable: 'AWS_SECRET_ACCESS_KEY'
                ]]) {
                    sh '''
                        aws sts get-caller-identity
                        kubectl apply -f k8s/deployment.yaml
                        kubectl apply -f k8s/service.yaml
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
