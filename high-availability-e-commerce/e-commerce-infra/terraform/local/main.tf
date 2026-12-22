locals {
  prefix = var.project_name
}

resource "aws_dynamodb_table" "carts" {
  name         = "${local.prefix}-carts"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "cartId"

  attribute {
    name = "cartId"
    type = "S"
  }

  ttl {
    attribute_name = "expiresAt"
    enabled        = true
  }
}

resource "aws_dynamodb_table" "order_idempotency" {
  name         = "${local.prefix}-order-idempotency"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "idempotencyKey"

  attribute {
    name = "idempotencyKey"
    type = "S"
  }

  ttl {
    attribute_name = "expiresAt"
    enabled        = true
  }
}

resource "aws_db_instance" "orders" {
  identifier              = "${local.prefix}-order-db"
  engine                  = "postgres"
  engine_version          = "16.3"
  instance_class          = "db.t3.micro"
  allocated_storage       = 20
  db_name                 = "orderdb"
  username                = "orderapp"
  password                = "orderapp123"
  port                    = 5432
  publicly_accessible     = true
  skip_final_snapshot     = true
  deletion_protection     = false
  multi_az                = false
  backup_retention_period = 1

  lifecycle {
    ignore_changes = [port]
  }
}

