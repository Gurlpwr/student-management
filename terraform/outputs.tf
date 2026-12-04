output "ec2_public_ip" {
  description = "Adresse IP publique de l'instance EC2"
  value       = aws_instance.student_app.public_ip
}

output "app_url" {
  description = "URL d'accès à l'application Student Management"
  value       = "http://${aws_instance.student_app.public_ip}:8089/student/students/getAllStudents"
}
