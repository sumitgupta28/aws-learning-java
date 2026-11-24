variable "endpoint" {
  description = "AWS endpoint override. Floci listens on 4566."
  type        = string
  default     = "http://localhost:4566"
}

variable "region" {
  type    = string
  default = "us-east-1"
}

# Names are prefixed with "cdc" so this demo can share one Floci instance with ../../outbox-pattern-table.
variable "orders_table" {
  type    = string
  default = "cdc_orders"
}

variable "processed_events_table" {
  type    = string
  default = "cdc_processed_events"
}

variable "payment_queue" {
  type    = string
  default = "cdc-from-order-to-payment-queue"
}

variable "pipe_name" {
  type    = string
  default = "cdc-order-inserts-to-sqs"
}
