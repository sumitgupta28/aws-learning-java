variable "aws_region" {
  description = "AWS-compatible region"
  type        = string
  default     = "us-east-1"
}

variable "project_name" {
  description = "Resource prefix"
  type        = string
  default     = "hae"
}

variable "floci_endpoint" {
  description = "Floci control-plane endpoint"
  type        = string
  default     = "http://localhost:4566"
}

variable "container_floci_endpoint" {
  description = "Floci endpoint addressable from ECS tasks"
  type        = string
  default     = "http://floci:4566"
}

variable "rds_proxy_host" {
  description = "Floci RDS proxy host addressable from ECS tasks"
  type        = string
  default     = "floci"
}

variable "rds_proxy_port" {
  description = "Floci RDS proxy port addressable from ECS tasks"
  type        = number
  default     = 7001
}

variable "ecs_image" {
  description = "Locally preloaded application image used by Floci ECS"
  type        = string
  default     = "hae/order-service:local"
}

variable "desired_count" {
  description = "Number of local ECS tasks"
  type        = number
  default     = 1
}

