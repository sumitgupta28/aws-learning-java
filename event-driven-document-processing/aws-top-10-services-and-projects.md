# Top 10 AWS Services & Hands-On Project Blueprints

A practical reference guide covering the 10 most widely used AWS services every AWS engineer should know, paired with 3 production-style project blueprints to gain real-world experience.

---

## Part 1: 10 Most Used AWS Services

### Compute
1. **Amazon EC2 (Elastic Compute Cloud)** – Virtual servers in the cloud. Essential to understand instance families, AMIs, security groups, Auto Scaling groups, and SSH/SSM access.
2. **AWS Lambda** – Serverless compute that runs code in response to events without managing servers. Key for event-driven workloads, lightweight APIs, and automation.
3. **Amazon ECS / EKS (Container Services)** – Managed orchestration for Docker containers. **ECS** is AWS's native orchestrator (often paired with **AWS Fargate** for serverless containers), while **EKS** is managed Kubernetes.

### Storage & Database
4. **Amazon S3 (Simple Storage Service)** – Highly durable object storage used for everything from application assets and backups to data lakes and static website hosting. Know bucket policies, versioning, lifecycle rules, and storage classes.
5. **Amazon RDS (Relational Database Service)** – Managed relational databases (PostgreSQL, MySQL, Oracle, SQL Server, and **Aurora**). Crucial to know Multi-AZ deployments, read replicas, automated backups, and parameter groups.
6. **Amazon DynamoDB** – Fully managed, single-digit-millisecond NoSQL key-value/document database. Essential for serverless architectures, high-scale workloads, and caching/session state.

### Networking & Delivery
7. **Amazon VPC (Virtual Private Cloud)** – Your isolated virtual network in AWS. Every engineer needs a solid grasp of subnets (public vs. private), route tables, NAT gateways, Internet gateways, and NACLs.
8. **Amazon Route 53 & CloudFront** – **Route 53** handles DNS and health checks/routing policies; **CloudFront** is AWS's global CDN for low-latency content delivery and SSL/TLS termination at the edge.

### Security & Identity
9. **AWS IAM (Identity and Access Management)** – Controls who can do what across your AWS account. Mastering users, roles, policies, least-privilege principles, and trust relationships is non-negotiable.

### Integration & Observability
10. **Amazon CloudWatch** – Monitoring, logging, and alerting for your infrastructure and applications. You'll use it constantly for log aggregation, custom metrics, dashboards, and alarms. *(Closely tied to **SQS/SNS** for decoupled messaging, which is right behind it in day-to-day usage.)*

---

## Part 2: 3 Hands-On Project Blueprints

### Project 1: Event-Driven Media & Document Processing Platform
A web app where users upload images or PDFs (invoices, receipts, photos) and the backend asynchronously processes them—generating thumbnails, extracting metadata/text, and serving the results via a fast CDN.

* **Services Used:** `S3`, `Lambda`, `DynamoDB`, `CloudFront`, `Route 53`, `IAM`, `CloudWatch`
* **Architecture Flow:**
  1. Users request a **presigned S3 URL** via an API so files upload directly from the browser to an **S3** ingest bucket (never bottlenecking your backend).
  2. An `S3:ObjectCreated` event triggers an **AWS Lambda** function that resizes the image or parses metadata and saves the processed output to a second **S3** bucket.
  3. **Lambda** writes file status (`PENDING` -> `COMPLETED`) and metadata into **DynamoDB**.
  4. **CloudFront** (fronted by a custom **Route 53** domain) serves the processed assets globally from the private S3 bucket using Origin Access Control (OAC).
  5. **IAM** enforces strict least-privilege roles so Lambda can only read from the ingest bucket and write to the output bucket and DynamoDB table.
  6. **CloudWatch** tracks Lambda cold starts, error rates, and sets up an alarm for failed invocations (or dead-letter queue spikes).
* **Real-World Skills Gained:** Presigned URL patterns, event-driven serverless orchestration, DynamoDB single-table modeling, and private S3 + CloudFront security.


## Part 3: How to Maximize Learning

* **Build it with Infrastructure as Code:** Use **Terraform** instead of clicking in the console. You'll learn IAM trust policies, VPC route tables, and security group dependencies much faster when you have to declare them explicitly.
* **Simulate failures:** Once it's running, intentionally kill an ECS task, break a security group rule, or trigger a Lambda timeout and debug it solely through **CloudWatch Logs**.
