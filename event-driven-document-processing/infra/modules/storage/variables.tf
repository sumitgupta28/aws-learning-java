variable "name_prefix" {
  description = "Prefix applied to infrastructure resources."
  type        = string
}

variable "frontend_origin" {
  description = "Exact browser origin allowed to upload directly to the ingest bucket."
  type        = string
}

variable "force_destroy" {
  description = "Allow Terraform to delete non-empty learning-environment buckets."
  type        = bool
  default     = false
}

variable "point_in_time_recovery_enabled" {
  description = "Enable DynamoDB point-in-time recovery."
  type        = bool
  default     = true
}
