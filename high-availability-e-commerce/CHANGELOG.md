# Changelog

## Unreleased

- Add the Java 21 Spring Boot order API, Gradle wrapper, and Java 21 daemon criteria.
- Add Floci Docker Compose infrastructure for local AWS validation.
- Add Terraform-managed Floci RDS PostgreSQL and DynamoDB cart/idempotency tables.
- Add product, cart, inventory, order, Flyway, and idempotency flows.
- Add focused inventory and idempotency unit tests.
- Verify the full local cart-to-order flow through Floci.
- Separate Product and Inventory persistence and add public feature gateways for future module extraction.
- Add ArchUnit rules that prevent cross-feature entity and repository access.
- Document future React/Tailwind shopper and admin applications with backend role enforcement.
- Provision Floci VPC, IAM, CloudWatch, ECR, ECS/Fargate, private EC2/SSM tooling, and Route 53 with Terraform.
- Run the API as a Floci-managed ECS task and verify logs, IAM policy behavior, task replacement, SSM commands, and
  private DNS.
- Add repeatable infrastructure smoke tests and a phase-wise deployment architecture document.

