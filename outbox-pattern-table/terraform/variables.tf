variable "endpoint" {
  description = "AWS endpoint override. Floci listens on 4566."
  type        = string
  default     = "http://localhost:4566"
}

variable "region" {
  type    = string
  default = "us-east-1"
}

variable "orders_table" {
  type    = string
  default = "orders"
}

variable "outbox_table" {
  type    = string
  default = "outbox_events"
}

variable "processed_events_table" {
  type    = string
  default = "processed_events"
}

variable "payment_queue" {
  type    = string
  default = "from-order-to-payment-queue"
}
