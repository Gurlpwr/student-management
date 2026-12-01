terraform {
  required_version = ">= 1.14.0, < 2.0.0"
  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 6.0"
    }
  }
  backend "local" {}
}

variable "account_id" {
  type = string
}
variable "cluster_role_name" {
  type = string
}
variable "node_role_name" {
  type = string
}
variable "subnet_ids" {
  type = list(string)
  validation {
    condition     = length(var.subnet_ids) == 2 && length(distinct(var.subnet_ids)) == 2
    error_message = "Exactly two distinct subnets are required."
  }
}

provider "aws" {
  region              = "us-east-1"
  allowed_account_ids = [var.account_id]
  default_tags {
    tags = {
      Project   = "student-management-course"
      ManagedBy = "Terraform"
    }
  }
}

data "aws_iam_role" "cluster" {
  name = var.cluster_role_name
}
data "aws_iam_role" "node" {
  name = var.node_role_name
}

resource "aws_eks_cluster" "course" {
  name     = "course-eks"
  role_arn = data.aws_iam_role.cluster.arn
  version  = "1.35"
  access_config {
    authentication_mode                         = "API_AND_CONFIG_MAP"
    bootstrap_cluster_creator_admin_permissions = true
  }
  upgrade_policy {
    support_type = "STANDARD"
  }
  vpc_config {
    subnet_ids              = var.subnet_ids
    endpoint_private_access = true
    endpoint_public_access  = true
    public_access_cidrs     = ["0.0.0.0/0"]
  }
}

resource "aws_eks_node_group" "course" {
  cluster_name    = aws_eks_cluster.course.name
  node_group_name = "course-node-group"
  node_role_arn   = data.aws_iam_role.node.arn
  subnet_ids      = var.subnet_ids
  capacity_type   = "ON_DEMAND"
  instance_types  = ["t3.medium"]
  ami_type        = "AL2023_x86_64_STANDARD"
  disk_size       = 20
  scaling_config {
    desired_size = 1
    min_size     = 1
    max_size     = 1
  }
  update_config {
    max_unavailable = 1
  }
}

output "cluster_name" {
  value = aws_eks_cluster.course.name
}
output "node_group_name" {
  value = aws_eks_node_group.course.node_group_name
}
output "region" {
  value = "us-east-1"
}
