resource "aws_route53_zone" "private" {
  name = "${local.prefix}.internal"

  vpc {
    vpc_id = aws_vpc.main.id
  }

  tags = {
    Environment = "local"
  }
}

resource "aws_route53_record" "tooling" {
  zone_id = aws_route53_zone.private.zone_id
  name    = "tooling.${local.prefix}.internal"
  type    = "A"
  ttl     = 60
  records = [aws_instance.tooling.private_ip]
}

resource "aws_route53_record" "order_service" {
  zone_id = aws_route53_zone.private.zone_id
  name    = "orders.${local.prefix}.internal"
  type    = "CNAME"
  ttl     = 60
  records = ["${aws_ecs_service.order_service.name}.hae-net"]
}

