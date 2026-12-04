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

data "aws_iam_role" "lab_role" {
  name = "LabRole"
}

data "aws_iam_role" "eks_node_role" {
  name = "c231366a5819305l18773622t1w799398370-LabEksNodeRole-5wE1tLea1MMg"
}

data "aws_vpc" "default" {
  default = true
}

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

resource "aws_eks_cluster" "student_eks" {
  name     = "student-eks"
  role_arn = data.aws_iam_role.lab_role.arn

  vpc_config {
    subnet_ids              = data.aws_subnets.eks_subnets.ids
    endpoint_public_access  = true
    endpoint_private_access = true
  }
}

resource "aws_security_group_rule" "allow_nodeport_30089" {
  type              = "ingress"
  from_port         = 30089
  to_port           = 30089
  protocol          = "tcp"
  cidr_blocks       = ["0.0.0.0/0"]
  security_group_id = aws_eks_cluster.student_eks.vpc_config[0].cluster_security_group_id
}

resource "aws_security_group_rule" "allow_frontend_nodeport_30080" {
  type              = "ingress"
  from_port         = 30080
  to_port           = 30080
  protocol          = "tcp"
  cidr_blocks       = ["0.0.0.0/0"]
  security_group_id = aws_eks_cluster.student_eks.vpc_config[0].cluster_security_group_id
}

resource "aws_eks_node_group" "student_nodes" {
  cluster_name    = aws_eks_cluster.student_eks.name
  node_group_name = "student-nodes"
  node_role_arn   = data.aws_iam_role.eks_node_role.arn
  subnet_ids      = data.aws_subnets.eks_subnets.ids
  instance_types  = ["t3.medium"]

  scaling_config {
    desired_size = 2
    max_size     = 2
    min_size     = 1
  }

  depends_on = [aws_eks_cluster.student_eks]
}

output "eks_cluster_name" {
  value = aws_eks_cluster.student_eks.name
}

output "eks_cluster_endpoint" {
  value = aws_eks_cluster.student_eks.endpoint
}
