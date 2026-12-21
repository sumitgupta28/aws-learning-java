variable "aws_region" {
  type    = string
  default = "us-east-1"
}

variable "endpoint_url" {
  type    = string
  default = "http://localhost:4566"
}

variable "lambda_endpoint_url" {
  type    = string
  default = "http://floci:4566"
}

variable "name_prefix" {
  type    = string
  default = "edp-local"
}

variable "frontend_origin" {
  type    = string
  default = "http://localhost:5179"
}

variable "lambda_jar_path" {
  type    = string
  default = "../../../processor-lambda/build/libs/document-processor.jar"
}
