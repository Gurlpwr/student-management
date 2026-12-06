output "cluster_name" {
  description = "Nom du cluster EKS"
  value       = aws_eks_cluster.this.name
}

output "cluster_endpoint" {
  description = "Endpoint API du cluster EKS"
  value       = aws_eks_cluster.this.endpoint
}

output "cluster_version" {
  description = "Version Kubernetes du cluster"
  value       = aws_eks_cluster.this.version
}

output "node_group_name" {
  description = "Nom du node group"
  value       = aws_eks_node_group.this.node_group_name
}

output "node_group_role_arn" {
  description = "ARN du role IAM utilise par les noeuds"
  value       = aws_eks_node_group.this.node_role_arn
}

output "region" {
  description = "Region AWS"
  value       = var.aws_region
}

output "kubeconfig_command" {
  description = "Commande pour configurer kubectl"
  value       = "aws eks update-kubeconfig --name ${aws_eks_cluster.this.name} --region ${var.aws_region}"
}
