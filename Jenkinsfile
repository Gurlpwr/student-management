pipeline {
    agent any

    tools {
        maven 'Maven3'
    }

    environment {
        SONAR_HOST_URL = 'http://sonarqube:9000'
        NEXUS_URL      = 'http://nexus:8081/repository/student-management-snapshots/'
        DOCKER_IMAGE   = 'hajerbgh/student-management'
        FRONTEND_IMAGE = 'hajerbgh/student-management-frontend'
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
                withCredentials([usernamePassword(credentialsId: 'nexus-credentials', usernameVariable: 'NEXUS_USER', passwordVariable: 'NEXUS_PASSWORD')]) {
                    sh '''
                        set -eu
                        settings=$(mktemp)
                        trap "rm -f $settings" EXIT

                        xml_escape() {
                            printf "%s" "$1" |
                                 sed -e "s/&/\\&amp;/g" \
                                    -e "s/</\\&lt;/g" \
                                    -e "s/>/\\&gt;/g"
                        }

                        {
                            printf "%s\n" "<settings>" "  <servers>" "    <server>" "      <id>nexus-snapshots</id>"
                            printf "      <username>%s</username>\n" "$(xml_escape "$NEXUS_USER")"
                            printf "      <password>%s</password>\n" "$(xml_escape "$NEXUS_PASSWORD")"
                            printf "%s\n" "    </server>" "  </servers>" "</settings>"
                        } > "$settings"

                        mvn -s "$settings" deploy -DskipTests \
                          -DaltDeploymentRepository="nexus-snapshots::$NEXUS_URL"
                    '''
                }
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
                        docker build -f frontend/Dockerfile.frontend \
                          -t "$FRONTEND_IMAGE:$BUILD_NUMBER" \
                          -t "$FRONTEND_IMAGE:latest" frontend
                        docker push "$FRONTEND_IMAGE:$BUILD_NUMBER"
                        docker push "$FRONTEND_IMAGE:latest"
                    '''
                }
            }
        }

        stage('Deploy to EKS (requires Ready nodes)') {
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
                        ready_nodes=$(kubectl get nodes -o jsonpath='{range .items[*]}{range .status.conditions[?(@.type=="Ready")]}{.status}{"\n"}{end}{end}' | awk '$0 == "True" { count++ } END { print count+0 }')
                        if [ "$ready_nodes" -eq 0 ]; then
                            echo "EKS deployment skipped: cluster has no registered nodes. Build, tests, analysis, and image publishing completed."
                            exit 0
                        fi
                        kubectl get nodes -o wide
                        kubectl apply -f k8s/mysql.yaml -f k8s/service.yaml \
                          -f k8s/frontend-nginx-config.yaml -f k8s/frontend.yaml
                        sed "s|image: hajerbgh/student-management:latest|image: $DOCKER_IMAGE:$BUILD_NUMBER|" \
                            k8s/deployment.yaml | kubectl apply -f -
                        kubectl set image deployment/student-management-frontend \
                          frontend="$FRONTEND_IMAGE:$BUILD_NUMBER"
                        kubectl rollout status deployment/mysql --timeout=180s
                        kubectl rollout status deployment/student-management --timeout=180s
                        kubectl rollout status deployment/student-management-frontend --timeout=180s
                        kubectl get pods,services -o wide
                    '''
                }
            }
        }
    }

    post {
        success {
            echo 'Pipeline DevOps terminé avec succès !'
            mail to: 'hajerbenghazi2003@gmail.com',
                 subject: "[Jenkins] ${env.JOB_NAME} #${env.BUILD_NUMBER} - SUCCESS",
                 body: """Le pipeline ${env.JOB_NAME} #${env.BUILD_NUMBER} s'est terminé avec succès.

Détails du build : ${env.BUILD_URL}
"""
        }
        failure {
            echo 'Échec du pipeline DevOps.'
            mail to: 'hajerbenghazi2003@gmail.com',
                 subject: "[Jenkins] ${env.JOB_NAME} #${env.BUILD_NUMBER} - FAILURE",
                 body: """Le pipeline ${env.JOB_NAME} #${env.BUILD_NUMBER} a échoué.

Consulte la console pour identifier l'erreur : ${env.BUILD_URL}console
"""
        }
    }
}
