terraform {
  required_providers {
    kubernetes = {
      source  = "hashicorp/kubernetes"
      version = "~> 2.30"
    }
  }
}

provider "kubernetes" {
  config_path = "~/.kube/config"
}

resource "kubernetes_deployment" "student_management" {
  metadata {
    name = "student-management"
    labels = {
      app = "student-management"
    }
  }

  spec {
    replicas = 1

    selector {
      match_labels = {
        app = "student-management"
      }
    }

    template {
      metadata {
        labels = {
          app = "student-management"
        }
      }

      spec {
        container {
          image = "hajerbgh/student-management:latest"
          name  = "student-management"

          port {
            container_port = 8089
          }

          env {
            name  = "SPRING_DATASOURCE_URL"
            value = "jdbc:mysql://host.docker.internal:3306/studentdb?createDatabaseIfNotExist=true"
          }
          env {
            name  = "SPRING_DATASOURCE_USERNAME"
            value = "root"
          }
          env {
            name  = "SPRING_DATASOURCE_PASSWORD"
            value = ""
          }
        }
      }
    }
  }
}

resource "kubernetes_service" "student_management_service" {
  metadata {
    name = "student-management-service"
  }

  spec {
    selector = {
      app = "student-management"
    }

    port {
      port        = 8089
      target_port = 8089
      node_port   = 30089
    }

    type = "NodePort"
  }
}
