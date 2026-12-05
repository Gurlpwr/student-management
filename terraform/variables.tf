variable "aws_region" {
  description = "AWS Academy Learner Lab region."
  type        = string
  default     = "us-east-1"
}

variable "cluster_name" {
  description = "Name of the EKS cluster."
  type        = string
  default     = "student-management-eks"
}

variable "cluster_role_name" {
  description = "Pre-created Learner Lab EKS cluster IAM role name."
  type        = string
}

variable "node_role_name" {
  description = "Pre-created Learner Lab EKS node IAM role name."
  type        = string
}

variable "allowed_cidr" {
  description = "Public IPv4 CIDR allowed to reach the Kubernetes API, normally your-ip/32."
  type        = string

  validation {
    condition     = can(cidrnetmask(var.allowed_cidr))
    error_message = "allowed_cidr must be a valid IPv4 CIDR, for example 203.0.113.10/32."
  }
}

variable "node_instance_type" {
  description = "Single worker node type allowed by Learner Lab."
  type        = string
  default     = "t3.medium"

  validation {
    condition     = contains(["t3.small", "t3.medium"], var.node_instance_type)
    error_message = "Use t3.small or t3.medium, both within the Learner Lab size limits."
  }
}
