variable "project_name" {
  description = "Prefix for every resource name."
  type        = string
  default     = "aws-sqs-sns"
}

variable "use_local_endpoint" {
  description = "true = provision into Floci (local AWS emulator); false = real AWS account."
  type        = bool
  default     = true
}

variable "local_endpoint" {
  description = "Floci endpoint as seen by Terraform (host machine)."
  type        = string
  default     = "http://localhost:4566"
}

variable "container_aws_endpoint_url" {
  description = "AWS_ENDPOINT_URL injected into the ECS containers when use_local_endpoint = true."
  type        = string
  default     = "http://floci:4566"
}

variable "aws_region" {
  description = "AWS region."
  type        = string
  default     = "us-east-1"
}

variable "notification_test_email" {
  description = "Optional email address subscribed to the welcome topic (AWS sends a confirmation mail first). Empty = no email subscription."
  type        = string
  default     = ""
}

variable "image_tag" {
  description = "Image tag deployed from the ECR repositories."
  type        = string
  default     = "latest"
}

variable "desired_count" {
  description = "Tasks per ECS service in real AWS. In Floci mode services are created with 0 tasks."
  type        = number
  default     = 1
}

variable "vpc_cidr" {
  description = "CIDR of the demo VPC."
  type        = string
  default     = "10.40.0.0/16"
}

variable "db_name" {
  description = "PostgreSQL database name."
  type        = string
  default     = "registration_db"
}

variable "db_username" {
  description = "PostgreSQL master user (RDS) / application user (local)."
  type        = string
  default     = "registration"
}

variable "db_instance_class" {
  description = "RDS instance class (real AWS only)."
  type        = string
  default     = "db.t4g.micro"
}

variable "db_allocated_storage" {
  description = "RDS storage in GiB (real AWS only)."
  type        = number
  default     = 20
}

variable "local_db_jdbc_url" {
  description = "JDBC URL used in Floci mode (the docker compose Postgres)."
  type        = string
  default     = "jdbc:postgresql://postgres:5432/registration_db"
}

variable "local_db_password" {
  description = "Password of the docker compose Postgres (Floci mode only; RDS uses a Secrets Manager managed password)."
  type        = string
  default     = "registration"
  sensitive   = true
}

variable "task_cpu" {
  description = "Fargate CPU units per task (Java services)."
  type        = number
  default     = 512
}

variable "task_memory" {
  description = "Fargate memory (MiB) per task (Java services)."
  type        = number
  default     = 1024
}
