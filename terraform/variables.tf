variable "aws_region" {
  description = "Region AWS cible (AWS Academy Learner Lab = us-east-1)"
  type        = string
  default     = "us-east-1"
}

variable "project_name" {
  description = "Nom du projet"
  type        = string
  default     = "student-management"
}

variable "cluster_name" {
  description = "Nom du cluster EKS"
  type        = string
  default     = "student-eks"
}

variable "kubernetes_version" {
  description = "Version Kubernetes EKS"
  type        = string
  default     = "1.31"
}

variable "node_instance_type" {
  description = "Type d'instance pour les noeuds EKS"
  type        = string
  default     = "t3.medium"
}

variable "node_desired_size" {
  description = "Nombre de noeuds desires"
  type        = number
  default     = 2
}

# AWS Academy Learner Lab: use the pre-created Lab roles (names can vary by lab).
# Detected in this lab (account 036696046984): LabEksClusterRole / LabEksNodeRole (suffixed).
variable "eks_cluster_role_name" {
  description = "Nom du role IAM existant pour le control plane EKS (Learner Lab)"
  type        = string
  default     = "c231366a5819305l18925333t1w036696-LabEksClusterRole-cmQC2DjNqZ7k"
}

variable "eks_node_role_name" {
  description = "Nom du role IAM existant pour les noeuds EKS (Learner Lab)"
  type        = string
  default     = "c231366a5819305l18925333t1w036696046-LabEksNodeRole-WEXqZlUlCfdv"
}
