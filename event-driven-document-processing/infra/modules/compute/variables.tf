variable "name_prefix" {
  description = "Prefix applied to compute resources."
  type        = string
}

variable "ingest_bucket_name" {
  type = string
}

variable "ingest_bucket_arn" {
  type = string
}

variable "processed_bucket_arn" {
  type = string
}

variable "processed_bucket_name" {
  type = string
}

variable "documents_table_name" {
  type = string
}

variable "documents_table_arn" {
  type = string
}

variable "dlq_arn" {
  type = string
}

variable "lambda_jar_path" {
  description = "Path to the Phase 3 Shadow JAR."
  type        = string
}

variable "aws_region" {
  type = string
}

variable "lambda_endpoint_url" {
  description = "Optional endpoint reachable from Floci Lambda containers."
  type        = string
  default     = ""
}

variable "lambda_timeout_seconds" {
  type    = number
  default = 120
}

variable "lambda_memory_mb" {
  type    = number
  default = 1024
}

variable "maximum_retry_attempts" {
  type    = number
  default = 1
}
