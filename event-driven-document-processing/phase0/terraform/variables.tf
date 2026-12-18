variable "endpoint" {
  description = "Browser and Terraform accessible Floci endpoint."
  type        = string
  default     = "http://localhost:4566"
}

variable "lambda_endpoint" {
  description = "Floci endpoint reachable by Lambda containers on the Docker network."
  type        = string
  default     = "http://floci:4566"
}

variable "region" {
  type    = string
  default = "us-east-1"
}
