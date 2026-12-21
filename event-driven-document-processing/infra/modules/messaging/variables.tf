variable "name_prefix" {
  description = "Prefix applied to messaging resources."
  type        = string
}

variable "message_retention_seconds" {
  description = "DLQ message retention."
  type        = number
  default     = 1209600
}
