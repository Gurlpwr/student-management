pipeline {
    agent any

    tools {
        maven 'Maven3'
    }

    environment {
        SONAR_HOST_URL = 'http://sonarqube:9000'
        NEXUS_URL      = 'http://nexus:8081/repository/student-management-snapshots/'
        DOCKER_IMAGE   = 'hajerbgh/student-management'
        AWS_REGION     = 'us-east-1'
        EKS_CLUSTER    = 'student-eks'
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
                    sh '''
                        set -eu
                        printf '%s' "$DOCKER_PASS" | docker login -u "$DOCKER_USER" --password-stdin
                        trap 'docker logout >/dev/null 2>&1 || true' EXIT
                        docker build -t "$DOCKER_IMAGE:$BUILD_NUMBER" -t "$DOCKER_IMAGE:latest" .
                        docker push "$DOCKER_IMAGE:$BUILD_NUMBER"
                        docker push "$DOCKER_IMAGE:latest"
                    '''
                }
            }
        }

        stage('Deploy to EKS') {
            steps {
                withCredentials([file(credentialsId: 'aws-credentials', variable: 'AWS_CREDENTIALS_FILE')]) {
                    sh '''
                        set -eu
                        export AWS_SHARED_CREDENTIALS_FILE="$AWS_CREDENTIALS_FILE"
                        export AWS_DEFAULT_REGION="$AWS_REGION"
                        KUBECONFIG_DIR=$(mktemp -d "$WORKSPACE/.kube.XXXXXX")
                        trap 'rm -rf "$KUBECONFIG_DIR"' EXIT
                        export KUBECONFIG="$KUBECONFIG_DIR/config"

                        aws sts get-caller-identity
                        aws eks update-kubeconfig --name "$EKS_CLUSTER" --region "$AWS_REGION"
                        kubectl get nodes
                        kubectl apply -f k8s/mysql.yaml -f k8s/service.yaml
                        sed "s|image: hajerbgh/student-management:latest|image: $DOCKER_IMAGE:$BUILD_NUMBER|" \
                            k8s/deployment.yaml | kubectl apply -f -
                        kubectl rollout status deployment/mysql --timeout=180s
                        kubectl rollout status deployment/student-management --timeout=180s
                        kubectl get pods,services -o wide
                    '''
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
