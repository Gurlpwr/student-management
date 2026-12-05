output "cluster_name" {
  description = "EKS cluster name."
  value       = aws_eks_cluster.student_management.name
}

output "region" {
  description = "AWS region containing the cluster."
  value       = var.aws_region
}

output "configure_kubectl" {
  description = "Run this command to configure kubectl."
  value       = "aws eks update-kubeconfig --region ${var.aws_region} --name ${aws_eks_cluster.student_management.name}"
}
