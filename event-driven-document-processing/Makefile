.PHONY: phase0-build phase0-start phase0-stop phase0-reset phase0-verify phase0-destroy \
	phase2-test phase2-run phase2-build phase3-test phase3-build \
	phase4-install phase4-test phase4-run phase4-build \
	infra-validate phase1-plan phase1-apply phase1-destroy phase5-plan

phase0-build:
	cd phase0/lambda-probe && ./gradlew clean test shadowJar

phase0-start:
	docker compose up -d --wait floci

phase0-stop:
	docker compose down

phase0-reset: phase0-destroy
	docker compose down -v

phase0-destroy:
	cd phase0/terraform && terraform destroy -auto-approve -input=false

phase0-verify: phase0-build phase0-start
	./phase0/verify.sh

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
