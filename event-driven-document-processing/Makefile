.PHONY: floci-start floci-stop floci-reset \
	phase2-test phase2-run phase2-build phase3-test phase3-build \
	phase4-install phase4-test phase4-run phase4-build \
	infra-validate phase1-plan phase1-apply phase1-destroy phase5-plan

floci-start:
	docker compose up -d --wait floci

floci-stop:
	docker compose down

floci-reset:
	docker compose down -v

phase2-test:
	cd backend && ./gradlew test

phase2-build:
	cd backend && ./gradlew bootJar

phase2-run:
	cd backend && ./gradlew bootRun

phase3-test:
	cd processor-lambda && ./gradlew test

phase3-build:
	cd processor-lambda && ./gradlew clean test shadowJar

phase4-install:
	cd frontend && npm install

phase4-test:
	cd frontend && npm test

phase4-build:
	cd frontend && npm run build

phase4-run:
	cd frontend && npm run dev

infra-validate:
	terraform -chdir=infra/envs/local init -backend=false
	terraform -chdir=infra/envs/local validate
	terraform -chdir=infra/envs/aws init -backend=false
	terraform -chdir=infra/envs/aws validate

phase1-plan: phase3-build
	terraform -chdir=infra/envs/local plan -out=tfplan

phase1-apply: phase1-plan
	terraform -chdir=infra/envs/local apply tfplan

phase1-destroy:
	terraform -chdir=infra/envs/local destroy

phase5-plan: phase3-build
	@test -f infra/envs/aws/terraform.tfvars || \
		(echo "Copy terraform.tfvars.example to terraform.tfvars first" && exit 1)
	terraform -chdir=infra/envs/aws plan -out=tfplan
