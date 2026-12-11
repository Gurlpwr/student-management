terraform {
  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.0"
    }
  }
}

provider "aws" {
  region = "us-east-1"
}

# Roles fournis par le AWS Learner Lab
data "aws_iam_role" "lab_role" {
  name = "LabRole"
}

# Role dedie aux noeuds s'il existe dans ce lab, sinon LabRole
data "aws_iam_roles" "eks_node_roles" {
  name_regex = ".*LabEksNodeRole.*"
}

locals {
  node_role_name = length(data.aws_iam_roles.eks_node_roles.names) > 0 ? tolist(data.aws_iam_roles.eks_node_roles.names)[0] : "LabRole"
}

data "aws_iam_role" "node_role" {
  name = local.node_role_name
}

data "aws_vpc" "default" {
  default = true
}

# us-east-1e n'est pas supporte par EKS
data "aws_subnets" "eks_subnets" {
  filter {
    name   = "vpc-id"
    values = [data.aws_vpc.default.id]
  }
  filter {
    name   = "availability-zone"
    values = ["us-east-1a", "us-east-1b", "us-east-1c", "us-east-1d", "us-east-1f"]
  }
}

resource "aws_eks_cluster" "grades" {
  name     = "grades-eks"
  role_arn = data.aws_iam_role.lab_role.arn

  vpc_config {
    subnet_ids              = data.aws_subnets.eks_subnets.ids
    endpoint_public_access  = true
    endpoint_private_access = true
  }
}

# Ouvre le NodePort du service Grades
resource "aws_security_group_rule" "allow_grades_nodeport" {
  type              = "ingress"
  from_port         = 30090
  to_port           = 30090
  protocol          = "tcp"
  cidr_blocks       = ["0.0.0.0/0"]
  security_group_id = aws_eks_cluster.grades.vpc_config[0].cluster_security_group_id
}

resource "aws_eks_node_group" "grades_nodes" {
  cluster_name    = aws_eks_cluster.grades.name
  node_group_name = "grades-nodes"
  node_role_arn   = data.aws_iam_role.node_role.arn
  subnet_ids      = data.aws_subnets.eks_subnets.ids
  instance_types  = ["t3.medium"]

  scaling_config {
    desired_size = 2
    max_size     = 2
    min_size     = 1
  }

  depends_on = [aws_eks_cluster.grades]
}

output "eks_cluster_name" {
  value = aws_eks_cluster.grades.name
}

output "eks_cluster_endpoint" {
  value = aws_eks_cluster.grades.endpoint
}

output "node_role_used" {
  value = local.node_role_name
}
