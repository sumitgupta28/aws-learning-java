resource "aws_vpc" "main" {
  cidr_block           = "10.42.0.0/16"
  enable_dns_support   = true
  enable_dns_hostnames = true

  tags = {
    Name = "${local.prefix}-vpc"
  }
}

resource "aws_subnet" "application" {
  for_each = {
    a = {
      cidr = "10.42.10.0/24"
      az   = "${var.aws_region}a"
    }
    b = {
      cidr = "10.42.11.0/24"
      az   = "${var.aws_region}b"
    }
  }

  vpc_id            = aws_vpc.main.id
  cidr_block        = each.value.cidr
  availability_zone = each.value.az

  tags = {
    Name = "${local.prefix}-application-${each.key}"
  }
}

resource "aws_security_group" "application" {
  name        = "${local.prefix}-application"
  description = "Order API network boundary"
  vpc_id      = aws_vpc.main.id

  ingress {
    description = "Application port from the private application network"
    from_port   = 8099
    to_port     = 8099
    protocol    = "tcp"
    cidr_blocks = [aws_vpc.main.cidr_block]
  }

  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }

  tags = {
    Name = "${local.prefix}-application"
  }
}

