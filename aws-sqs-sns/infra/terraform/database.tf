# Real AWS: RDS PostgreSQL 16 in the private subnets, password generated and stored by RDS in Secrets Manager.
# Floci mode: no RDS; the tasks point at the docker compose Postgres.

resource "aws_db_subnet_group" "main" {
  count      = local.is_local ? 0 : 1
  name       = "${var.project_name}-db"
  subnet_ids = aws_subnet.private[*].id
}

resource "aws_db_instance" "main" {
  count = local.is_local ? 0 : 1

  identifier     = "${var.project_name}-db"
  engine         = "postgres"
  engine_version = "16"
  instance_class = var.db_instance_class

  db_name                     = var.db_name
  username                    = var.db_username
  manage_master_user_password = true # secret JSON {"username","password"} in Secrets Manager

  allocated_storage     = var.db_allocated_storage
  max_allocated_storage = var.db_allocated_storage * 2
  storage_type          = "gp3"
  storage_encrypted     = true

  db_subnet_group_name   = aws_db_subnet_group.main[0].name
  vpc_security_group_ids = [aws_security_group.db.id]
  publicly_accessible    = false
  multi_az               = false

  backup_retention_period = 1
  skip_final_snapshot     = true # demo: destroy without a final snapshot
  deletion_protection     = false
  apply_immediately       = true
}

locals {
  db_jdbc_url = local.is_local ? var.local_db_jdbc_url : "jdbc:postgresql://${aws_db_instance.main[0].address}:${aws_db_instance.main[0].port}/${var.db_name}"

  # ARN of the RDS-managed secret; ECS extracts the "password" key into SPRING_DATASOURCE_PASSWORD.
  db_secret_arn = local.is_local ? null : aws_db_instance.main[0].master_user_secret[0].secret_arn
}
