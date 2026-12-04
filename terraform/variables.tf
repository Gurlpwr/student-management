variable "aws_region" {
  description = "Région AWS cible"
  type        = string
  default     = "eu-west-3"
}

variable "project_name" {
  description = "Nom du projet"
  type        = string
  default     = "student-management"
}

variable "instance_type" {
  description = "Type d'instance EC2 (t3.micro éligible Free Tier)"
  type        = string
  default     = "t3.micro"
}

variable "allowed_ssh_cidr" {
  description = "Plage IP autorisée pour SSH"
  type        = string
  default     = "0.0.0.0/0"
}
