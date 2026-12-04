locals {
  services = toset(["frontend", "registration-service", "notification-worker"])
}

resource "aws_ecr_repository" "service" {
  for_each = local.services

  name                 = "${var.project_name}/${each.key}"
  image_tag_mutability = "MUTABLE" # "latest" is re-pushed by the README's build commands
  force_delete         = true

  image_scanning_configuration {
    scan_on_push = true
  }
}

resource "aws_ecr_lifecycle_policy" "service" {
  for_each   = aws_ecr_repository.service
  repository = each.value.name

  policy = jsonencode({
    rules = [{
      rulePriority = 1
      description  = "Keep the last 10 images"
      selection = {
        tagStatus   = "any"
        countType   = "imageCountMoreThan"
        countNumber = 10
      }
      action = { type = "expire" }
    }]
  })
}
