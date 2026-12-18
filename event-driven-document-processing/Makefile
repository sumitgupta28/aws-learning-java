.PHONY: phase0-build phase0-start phase0-stop phase0-reset phase0-verify phase0-destroy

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
