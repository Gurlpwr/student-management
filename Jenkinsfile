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
                // AWS Academy Learner Lab: credentials are TEMPORARY and include a session token.
                // Create 3 Jenkins "Secret text" credentials with these exact IDs:
                //   aws-access-key-id
                //   aws-secret-access-key
                //   aws-session-token
                withCredentials([
                    string(credentialsId: 'aws-access-key-id', variable: 'AWS_ACCESS_KEY_ID'),
                    string(credentialsId: 'aws-secret-access-key', variable: 'AWS_SECRET_ACCESS_KEY'),
                    string(credentialsId: 'aws-session-token', variable: 'AWS_SESSION_TOKEN')
                ]) {
                    sh '''
                        set -e
                        export AWS_DEFAULT_REGION="${AWS_REGION}"

                        echo "== Ensure awscli + kubectl =="
                        export PATH="$HOME/bin:/var/jenkins_home/bin:$PATH"
                        if ! command -v aws >/dev/null 2>&1; then
                          echo "Installing awscli v2 (user install)..."
                          mkdir -p "$HOME/bin" /tmp/awscli
                          curl -sSL "https://awscli.amazonaws.com/awscli-exe-linux-x86_64.zip" -o /tmp/awscliv2.zip
                          rm -rf /tmp/aws && unzip -q -o /tmp/awscliv2.zip -d /tmp
                          /tmp/aws/install --install-dir "$HOME/.aws-cli" --bin-dir "$HOME/bin" --update || /tmp/aws/install --install-dir "$HOME/.aws-cli" --bin-dir "$HOME/bin"
                        fi
                        if ! command -v kubectl >/dev/null 2>&1; then
                          echo "Installing kubectl..."
                          mkdir -p "$HOME/bin"
                          curl -sSLo "$HOME/bin/kubectl" "https://dl.k8s.io/release/$(curl -sSL https://dl.k8s.io/release/stable.txt)/bin/linux/amd64/kubectl"
                          chmod +x "$HOME/bin/kubectl"
                        fi
                        aws --version
                        kubectl version --client

                        echo "== AWS identity =="
                        aws sts get-caller-identity

                        if [ -z "${EKS_CLUSTER_NAME}" ]; then
                            echo "EKS_CLUSTER_NAME is empty: skipping kubectl deploy."
                            echo "Set the EKS_CLUSTER_NAME parameter to deploy manifests to EKS."
                            exit 0
                        fi

                        echo "== Configure kubeconfig =="
                        aws eks update-kubeconfig --name "${EKS_CLUSTER_NAME}" --region "${AWS_REGION}"

                        echo "== Cluster nodes (diagnostic) =="
                        kubectl get nodes -o wide || true

                        echo "== Deploy app (MySQL + app + service) =="
                        kubectl apply -f k8s/mysql-secret.yaml
                        kubectl apply -f k8s/mysql-deployment.yaml
                        kubectl apply -f k8s/mysql-service.yaml
                        kubectl rollout status deployment/mysql --timeout=300s || true

                        kubectl apply -f k8s/deployment.yaml
                        kubectl apply -f k8s/service.yaml

                        echo "== Pin image to this build =="
                        kubectl set image deployment/student-management student-management="${DOCKER_IMAGE}:${BUILD_NUMBER}" --record=false || true
                        kubectl rollout status deployment/student-management --timeout=300s

                        echo "== Deploy monitoring (Prometheus + Grafana) =="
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

                        echo "== Services / endpoints =="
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
