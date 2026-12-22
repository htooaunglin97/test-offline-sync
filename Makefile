SHELL := /bin/bash
.DEFAULT_GOAL := help

.PHONY: help dev db-up db-down db-logs backend frontend test test-backend test-frontend

help: ## Show available targets
	@grep -E '^[a-zA-Z0-9_-]+:.*?## ' $(MAKEFILE_LIST) | awk 'BEGIN {FS = ":.*?## "}; {printf "  \033[36m%-14s\033[0m %s\n", $$1, $$2}'

dev: ## Start the database, backend (8080) and frontend (4200)
	@./scripts/dev.sh

db-up: ## Start the PostgreSQL development database
	docker compose -f infra/compose/compose.yaml up -d db

db-down: ## Stop the development database (keeps its data volume)
	docker compose -f infra/compose/compose.yaml down

db-logs: ## Follow database logs
	docker compose -f infra/compose/compose.yaml logs -f db

backend: ## Run the backend with the Maven wrapper (requires JDK 25)
	@source scripts/java-env.sh && cd backend && ./mvnw spring-boot:run

frontend: ## Run the Angular dev server (proxies /api to localhost:8080)
	@cd frontend && npm start

test-backend: ## Run backend tests (Testcontainers PostgreSQL, requires JDK 25 and Docker)
	@source scripts/java-env.sh && cd backend && ./mvnw -B verify

test-frontend: ## Run frontend unit tests and the production build
	@cd frontend && CI=true npm test -- --watch=false && npm run build

test: test-backend test-frontend ## Run backend and frontend checks
