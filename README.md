# IntelliCredit AI – Enterprise Banking Loan Processing & Credit Intelligence Platform

A full-stack, 100% free & open-source enterprise loan origination, underwriting, and AI credit intelligence platform.

## Tech Stack
- **Backend:** Java 21 (Virtual Threads), Spring Boot 3.4, Spring Security (JWT HS256 + OAuth2 Resource Server + RBAC + IDOR protection), Spring Data JPA, Hibernate, MySQL 8.4, Apache Kafka 3.9 (KRaft), Redis 7.4, Spring AI + **Ollama**
- **Frontend:** React 19, Vite, Nginx (responsive FinTech UI with real-time validation & live DTI pre-check)
- **Testing:** JUnit 5, Mockito, Testcontainers (MySQL + Kafka)
- **DevOps:** Docker, Docker Compose, GitHub Actions CI/CD (`.github/workflows/ci.yml`)

---

## Key Capabilities
- **Multi-Factor Credit Scoring Engine (`CreditScoringEngine`):** Computes explainable **IntelliScore (0–100)**, **Risk Grade (`AAA`, `A`, `BBB`, `HIGH_RISK`)**, **Estimated DTI %**, **Recommended APR %**, and **Decision Recommendation (`AUTO_APPROVE`, `STANDARD_UNDERWRITE`, `MANUAL_UNDERWRITE`, `DECLINE_RISK`)**.
- **High-Traffic Resilience:** Java 21 Virtual Threads, HikariCP connection pooling, Redis-backed **Rate Limiter** (`120 req/min/IP`), Redis **Idempotency-Key** deduplication on `POST /api/loans`, and Redis caching.
- **Security Hardening:** Public `/api/auth/register` always assigns `APPLICANT`, Redis login brute-force lockout (5 attempts), IDOR ownership checks on `/api/loans/{id}` and `/audit`, strict Bean Validation, and HTTP security headers (`X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`).
- **Free Open-Source AI (Ollama):**
  - `POST /api/ai/loans/{loanId}/analyze`: Extracts financial facts & generates policy-grounded underwriting summaries using `llama3.2` + `PolicyRagService`.
  - `POST /api/ai/policies/ask`: RAG Banking Policy Assistant using `nomic-embed-text` + `SimpleVectorStore` + `llama3.2` with source citations (`POL-CR-101`, `POL-DTI-204`, `POL-KYC-309`).
- **Apache Kafka Async Workers:** Publishes and consumes `loan.events`, `document.verification`, and `notifications` topics.

---

## Free Open-Source AI Setup (Ollama)
Install [Ollama](https://ollama.com/) on your host machine and pull the two free models:
```powershell
ollama pull llama3.2
ollama pull nomic-embed-text
```

---

## Quick Start (Docker Compose)
1. Copy `.env.example` to `.env` and update secrets if deploying to staging/production.
2. Start all 5 containers (`mysql`, `redis`, `kafka`, `backend`, `frontend`):
   ```powershell
   cd "D:\IntelliCredit AI"
   docker compose up -d --build
   ```
3. Access the platform:
   - **Frontend UI:** http://localhost:3000
   - **Backend Swagger UI:** http://localhost:8081/swagger-ui/index.html
   - **Backend Health:** http://localhost:8081/actuator/health

### Demo Accounts (Password: `Password123!`)
- `applicant@intellicredit.ai` (`APPLICANT`)
- `officer@intellicredit.ai` (`LOAN_OFFICER`)
- `underwriter@intellicredit.ai` (`UNDERWRITER`)
- `admin@intellicredit.ai` (`ADMIN`)

---

## Running Tests
```powershell
docker run --rm -v "D:\IntelliCredit AI\Backend:/app" -v intellicredit_m2:/root/.m2 -w /app maven:3.9.9-eclipse-temurin-21 mvn test "-Dtest=AuthServiceTest,CreditScoringEngineTest,LoanServiceTest"
```
