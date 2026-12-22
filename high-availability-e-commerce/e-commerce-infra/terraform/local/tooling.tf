data "aws_iam_policy_document" "ec2_assume_role" {
  statement {
    actions = ["sts:AssumeRole"]

    principals {
      type        = "Service"
      identifiers = ["ec2.amazonaws.com"]
    }
  }
}

resource "aws_iam_role" "tooling" {
  name               = "${local.prefix}-tooling"
  assume_role_policy = data.aws_iam_policy_document.ec2_assume_role.json
}

resource "aws_iam_role_policy" "tooling" {
  name = "${local.prefix}-tooling-ssm"
  role = aws_iam_role.tooling.id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Effect = "Allow"
        Action = [
          "ssm:UpdateInstanceInformation",
          "ssmmessages:CreateControlChannel",
          "ssmmessages:CreateDataChannel",
          "ssmmessages:OpenControlChannel",
          "ssmmessages:OpenDataChannel",
          "ec2messages:AcknowledgeMessage",
          "ec2messages:DeleteMessage",
          "ec2messages:FailMessage",
          "ec2messages:GetEndpoint",
          "ec2messages:GetMessages",
          "ec2messages:SendReply"
        ]
        Resource = "*"
      },
      {
        Effect   = "Allow"
        Action   = ["rds:DescribeDBInstances"]
        Resource = "*"
      }
    ]
  })
}

resource "aws_iam_instance_profile" "tooling" {
  name = "${local.prefix}-tooling"
  role = aws_iam_role.tooling.name
}

resource "aws_security_group" "tooling" {
  name        = "${local.prefix}-tooling"
  description = "Private zero-ingress SSM tooling workload"
  vpc_id      = aws_vpc.main.id

  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }

  tags = {
    Name = "${local.prefix}-tooling"
  }
}

resource "aws_instance" "tooling" {
  ami                         = "ami-0123456789abcdef0"
  instance_type               = "t3.micro"
  subnet_id                   = aws_subnet.application["a"].id
  vpc_security_group_ids      = [aws_security_group.tooling.id]
  iam_instance_profile        = aws_iam_instance_profile.tooling.name
  associate_public_ip_address = false
  user_data_replace_on_change = true

  user_data = <<-EOT
    #!/bin/sh
    echo "HAE private tooling workload"
  EOT

  tags = {
    Name = "${local.prefix}-tooling"
    Role = "private-debugging"
  }
}

