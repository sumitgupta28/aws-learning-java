resource "aws_ecr_repository" "order_service" {
  name                 = "${local.prefix}-order-service"
  image_tag_mutability = "MUTABLE"
  force_delete         = true
}

