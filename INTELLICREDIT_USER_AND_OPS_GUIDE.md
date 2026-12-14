# IntelliCredit AI — Complete Pre-Use & Post-Use Documentation

**Live Application:** https://intellicredit-ai-psi.vercel.app  
**GitHub Repository:** https://github.com/musheer000/intellicredit-ai (`main`)

---

## 1. Architecture & Free Cloud Stack

| Layer | Service / Technology | Live Endpoint / Provider |
|---|---|---|
| **Frontend** | React 18 + Vite (Vercel) | https://intellicredit-ai-psi.vercel.app |
| **Core Backend** | Java 21 + Spring Boot 3.4.2 (Render) | `https://intellicredit-backend-3rc8.onrender.com` |
| **ML Microservice** | Python 3.12 + FastAPI + scikit-learn (Render) | `https://intellicredit-ml-service.onrender.com` |
| **Risk Microservice** | Java + Spring GraphQL + Kafka Consumer (Render) | `https://intellicredit-risk-service.onrender.com` |
| **Primary Database** | MySQL-compatible TiDB Cloud Serverless | `intellicredit-db` (permanent storage) |
| **Cache & Security Store** | Upstash Serverless Redis (TLS) | `intellicredit-redis` (JWT revocation, rate limit, idempotency) |
| **Event Streaming** | Aiven Apache Kafka (`Free-0`, `SASL_SSL`) | `intellicredit-kafka` (async loan & risk events) |

---

## 2. Before Using the Application (Pre-Use Checklist)

Check these items before running a live demo or onboarding users:

1. **Wake Free-Tier Backend Services (if idle > 15 minutes):**
   - Render Free instances spin down after 15 minutes of inactivity and take ~1–3 minutes to cold-start.
   - Before a live demo, open these health URLs once until they return `{"status":"UP"}`:
     - `https://intellicredit-backend-3rc8.onrender.com/actuator/health`
     - `https://intellicredit-risk-service.onrender.com/actuator/health`
     - `https://intellicredit-ml-service.onrender.com/health`
2. **Verify Demo Accounts or Register a New Account:**
   - **Quick Demo Sign-In** (password for all 4: `Password123!`):
     - **Applicant:** `applicant@intellicredit.ai`
     - **Loan Officer:** `officer@intellicredit.ai`
     - **Underwriter:** `underwriter@intellicredit.ai`
     - **Admin:** `admin@intellicredit.ai`
   - Or click **Create Account** to register a new `APPLICANT` user (password minimum 8 characters).
3. **Choose Display Currency & Theme:**
   - Use **`$ USD` / `₹ INR`** in the top header to switch all portfolio, table, simulator, and risk figures between USD (`$`) and Indian Rupees (`₹` in `en-IN` Lakhs/Crores at `1 USD = ₹84`).
   - Use **`☀ Light` / `☾ Dark`** to toggle theme preference.
4. **Input Validation Rules (Credit Application):**
   - **Purpose:** `3–120` characters
   - **Requested Amount:** `$1,000 – $5,000,000`
   - **Term:** `6 – 360` months
   - **Annual Income:** `>= $1,000`
   - **Credit Score:** `300 – 850`

---

## 3. Using the Application (4-Role End-to-End Flow)

1. **Applicant (`APPLICANT`):**
   - Click **Simulate Schedule & Stress Test** to preview monthly EMI, APR, +200bps stress DTI, GraphQL 5,000-trial Monte Carlo PD/ECL, and **Python ML (`python-ml-service`)** PD & Grade.
   - Ask the **Credit Policy Copilot** (`POL-CR-101`, `POL-DTI-204`, `POL-KYC-309`).
   - Submit the loan (`Idempotency-Key` prevents duplicate submissions) or withdraw (`Cancel`).
2. **Loan Officer (`LOAN_OFFICER`):**
   - View all applications in the **Underwriting Desk**, assign an officer, and stream an **AI Executive Underwriting Brief**.
3. **Underwriter (`UNDERWRITER`):**
   - Open any loan's **Underwriting Dossier** to inspect:
     - **Basel III Monte Carlo Credit Risk** (PD, LGD, ECL, 99% VaR, RAROC)
     - **ML Credit Intelligence & Macro Stress Test** (Python `LogisticRegression` + `IsolationForest` anomaly check + Base / Mild Recession / Severe Stagflation scenarios; automatic Java fallback if Python service is waking up)
     - **RBI Key Fact Statement (KFS) & Indian Standards** (CIBIL band, RBI FOIR `<= 50%` check, PSL tag such as `PSL_MSME`, INR `₹` EMI, 1% fee + 18% GST, 3-day cooling-off period, Nodal Grievance Officer)
   - Click **Auto-Underwrite** (STP decision) or **Approve / Request Docs / Decline** with audit notes.
4. **Admin (`ADMIN`):**
   - Monitor **Portfolio Summary**, **Risk & Compliance Mix**, **GraphQL Risk Snapshot**, **System Telemetry** (`/api/v1/admin/telemetry`), **Team & Access Control**, and **Policy Vault**.

---

## 4. After Using the Application (Post-Use Checklist)

1. **Data Persistence Check:**
   - **Permanent:** All users, loan applications, audit ledger entries, and RAG policy documents are stored in **TiDB Cloud MySQL**. Revoked JWTs and cache entries are stored in **Upstash Redis**.
   - **In-Memory Stream:** `intellicredit-risk-service` holds its live Kafka consumer event feed in memory; if that Render container restarts, its event counters reset while MySQL and Redis retain all records.
2. **Sign Out & Token Revocation:**
   - Click **Sign Out** when finished. `/api/auth/logout` revokes your active JWT in Upstash Redis so subsequent requests with the old token are rejected with `HTTP 401`.
3. **Export & Reporting:**
   - Use **Export CSV** in the Underwriting Desk for portfolio snapshots or **Print Dossier** inside any loan's dossier for compliance records.
4. **Keep-Alive & Future Updates:**
   - *(Optional)* Add a free 10-minute HTTP ping on **UptimeRobot** or **cron-job.org** to the 3 `/health` URLs above to eliminate Render Free cold starts.
   - To add new features, edit locally in `D:\IntelliCredit AI` and `git push` to `main` — **Vercel** and **Render** automatically rebuild and deploy.

---

## 5. Complete Verified Endpoint Reference

| Method & Path | Service | Purpose |
|---|---|---|
| `GET /actuator/health` | Backend / RiskService | Service liveness & readiness |
| `GET /health` | Python ML Service | Model status (`logreg-iforest-v1.0`) & AUC |
| `POST /api/auth/register`, `/login`, `/refresh`, `/logout`, `/change-password` | Backend | JWT auth, refresh, Redis token revocation |
| `POST /api/loans`, `/simulate`, `/ml-preview`, `/indian-compliance-check`, `/validate-source-url` | Backend | Loan creation, EMI stress test, Python ML preview, PAN/Aadhaar/KFS check, SSRF guard |
| `GET /api/loans`, `/my`, `/summary`, `/analytics` | Backend | Paginated loans, portfolio KPIs & mix |
| `GET /api/loans/{id}/audit`, `/risk-simulation`, `/ml-intelligence`, `/rbi-kfs`, `/cross-service-events` | Backend | Audit trail, Basel III Monte Carlo, Python ML, RBI KFS, RiskService events |
| `PATCH /api/loans/{id}/assign`, `/decision`, `/cancel` & `POST /{id}/auto-decision` | Backend | Officer assignment, manual/STP underwriting, withdrawal |
| `POST /api/ai/loans/{id}/analyze`, `/analyze/stream`, `/policies/ask` & `GET/POST /api/ai/policies` | Backend | AI brief (sync + SSE) & RAG Policy Copilot |
| `GET /api/stream/events` | Backend | Live SSE desk event stream |
| `GET /api/admin/users`, `/officers`, `POST /api/admin/users`, `GET /api/v1/admin/telemetry` | Backend | User management & Micrometer/JVM telemetry |
| `POST /graphql` (`portfolioRiskSnapshot`, `simulateCreditRisk`, `loanRiskEvents`) | RiskService | GraphQL CQRS risk analytics & Monte Carlo |
