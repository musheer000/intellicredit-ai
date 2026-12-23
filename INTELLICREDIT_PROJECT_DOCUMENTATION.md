# IntelliCredit AI — Complete Project Documentation

**Live Application:** https://intellicredit-ai-psi.vercel.app  
**Backend API:** https://intellicredit-backend-3rc8.onrender.com  
**Repository:** https://github.com/musheer000/intellicredit-ai  
**Founder:** Shaik Musheer (`intellicreditai.support@gmail.com`)

---

## 1. What Is IntelliCredit AI?

**IntelliCredit AI** is a full-stack, **human-in-the-loop credit appraisal, risk intelligence, and digital lending platform** designed for banks, NBFCs, MSME lenders, and borrowers.

Traditional lending suffers from slow manual financial spreading, undetected GST/bank/ITR mismatches, inconsistent Credit Appraisal Memorandums (CAM), and opaque borrower rejections. IntelliCredit AI solves this by combining:
- **Deterministic Credit & Financial Spreading Engines (Java 21)** for ratios (`DSCR`, `ICR`, `TOL/TNW`), `Basel III` Monte Carlo risk (`PD`, `LGD`, `ECL`, `99% VaR`, `RAROC`), and `RBI` compliance (`KFS`, `FOIR`, `Cooling-Off`).
- **Multi-Model Machine Learning & NLP Microservice (Python FastAPI + scikit-learn)** for ensemble default prediction, anomaly detection, counterfactual What-If optimization, and GSTIN/statement NLP risk extraction.
- **Strict 4-Role Maker-Checker Governance** (`Applicant`, `Loan Officer`, `Underwriter`, `Sole Admin`) ensuring AI assists with analysis and drafting while **authorized human officers retain final sanction and disbursement authority**.

---

## 2. Technology Stack

| Layer | Technologies Used |
| :--- | :--- |
| **Frontend** | React 19, Vite 6, CSS3 (Dark/Light themes, responsive mobile/desktop layout), Web `SpeechSynthesis` API, Server-Sent Events (`SSE`) |
| **Core Backend** | Java 21, Spring Boot 3, Spring Security (OAuth2 Resource Server / HS256 JWT), Spring Data JPA / Hibernate, Spring Cache, Maven |
| **Python AI / ML Service** | Python 3, FastAPI, Pydantic, NumPy, `scikit-learn` (`LogisticRegression`, `GradientBoostingClassifier`, `RandomForestClassifier`, `IsolationForest`, `StandardScaler`) |
| **Risk Microservice** | Java / Spring Boot GraphQL CQRS Risk Event & Monte Carlo Simulation Service (`RiskService`) |
| **Databases & Caching** | PostgreSQL (Aiven / JPA), Redis (Upstash — JWT revocation, refresh tokens, login lockout, caching) |
| **Messaging & Streaming** | Apache Kafka (loan & risk event streaming), `SSE` (`/api/stream/events`, `/api/ai/*/stream`) |
| **Email & Auth Security** | BCrypt password hashing, 6-digit Email OTP verification (HTTPS Gmail Apps Script relay), SSRF URL Guard, RBAC |
| **DevOps & Hosting** | Docker / Docker Compose, GitHub Actions CI/CD (`pytest` + `mvn verify` + Vite build), Vercel (Frontend + API proxy), Render (Backend, ML, Risk services) |

---

## 3. System Architecture

```text
[ React 19 + Vite (Vercel) ]
          |
          +--> /api/*      --> [ Spring Boot 3 Core Backend (Java 21, Render) ]
          |                        |-- PostgreSQL (Users, Loans, Lifecycle, Consents, Grievances, Model Logs)
          |                        |-- Redis (JWT Revocation, Refresh Tokens, Brute-Force Lockout)
          |                        |-- Kafka (Loan & Fraud Event Streaming)
          |                        |-- HTTP/Circuit Breaker --> [ Python FastAPI ML Service (scikit-learn) ]
          |                        +-- HTTP/Circuit Breaker --> [ GraphQL Risk Service (Monte Carlo VaR) ]
          +-- /graphql     --> [ RiskService GraphQL Endpoint ]
```

**Resilience Pattern:** Both `ResilientMlGateway` and `ResilientRiskGateway` use bounded timeouts (`1200ms` connect / `2000–2500ms` read) and a **45-second fast-fallback circuit breaker** so the platform stays responsive with deterministic Java fallbacks even when downstream containers are cold-starting.

---

## 4. Roles & Responsibilities (Maker-Checker Matrix)

### A. Applicant (`APPLICANT`)
- **Pre-Qualification & Simulation (`Apply & Simulate`):**
  - 1-click Loan Presets (`Working Capital`, `Equipment / CNC`, `Home / Mortgage`, `Personal`).
  - Reverse **Safe Loan Affordability Calculator** (`43%` DTI cap) & **Side-by-Side Tenure Comparison**.
  - Instant EMI, `+200 bps` Stress Test, GraphQL Monte Carlo risk, Python ML preview, and **AI Pre-Scan Statement**.
  - 4-item Document Readiness Checklist (`PAN/KYC`, `6-Mo Bank Statement`, `GST-3B/ITR`, `Collateral`).
- **AI & ML Hub:**
  - **Python Multi-Model Ensemble & What-If Optimizer** (`LogReg + GBDT + RandomForest`).
  - **Python NLP Document Risk & GSTIN Extractor**.
  - **ML Credit Coach**, **Loan Time Machine** (month-by-month income/rate shock), **Cash-Flow Heartbeat** (optimal EMI date), **Prepayment Foreclosure Slider**, **Instant PAN/Aadhaar Verhoeff KYC + RBI KFS Preview**, and **Pre-Submission Counter-Offers**.
- **Loan Journey & Lifecycle (`My Applications`):**
  - **Action Inbox** for pending document uploads or sanction e-Sign.
  - **4-Stage Live Tracker**, **Submit Requested Documents**, **Path to Approval**, **Co-Applicants/Guarantors**, **Sanction KFS Acceptance & e-Sign** (`14-day` expiry), **e-Mandate**, **Part-Payment / Foreclosure**, **3-Day RBI Cooling-Off Exit**, **Download KFS & Sanction Statement**, and **Multilingual Voice Loan Guide** (`English`, `Hindi`, `Kannada`).
- **Profile, Privacy & Support (`Profile & Security`):**
  - Editable Profile Card, **DPDP / RBI AA Consent Centre** (grant & withdraw), **Grievance Redressal Desk** (Nodal Officer + 48h SLA), and **Download My Credit Data (`.json`)**.

### B. Loan Officer (`LOAN_OFFICER`)
- **Case Assignment & Verification:** Assign submitted loans, request missing KYC/GST/bank documents (`DOCUMENT_VERIFICATION`), and run **KYC/AML + Video KYC + Sanctions Screening** and **Document Forensics** (SHA-256 duplicate & tamper checks).
- **Credit Appraisal & Spreading Engine (`CreditAppraisalEngine`):**
  - Standardizes `DSCR`, `ICR`, and `TOL/TNW`.
  - Reconciles `GST Turnover vs. Bank Credits vs. ITR` (flags `>15%` circular-trading divergence).
  - Applies collateral haircuts (`Machinery 35%`, `Property 25%`, `Liquid FD 10%`), calculates `LTV %`, and verifies `CERSAI` & clear title.
  - Classifies Early Warning `SMA-0 / SMA-1 / SMA-2 / NPA` and drafts an editable **Credit Appraisal Memorandum (CAM)**.
- **Explainable Tools:** `Evidence-Linked CAM` (highlights unsupported claims), `Money Trail Graph` (circular transaction cycle detection), and `Maker: Initiate Disbursement`.
- **Strict Boundary:** Cannot execute final `APPROVED` / `REJECTED` or `auto-decision` (`403 Forbidden`).

### C. Underwriter (`UNDERWRITER`)
- **Dual-Mode Decision Studio (`UnderwriterDecisionEngine`):**
  - **Standard Review (Core):** 5 policy gates (`KYC/Docs`, `Bureau >= 680`, `FOIR <= 50%`, `LTV <= 85% & Security`, `Fraud & Earnings`).
  - **Deep-Dive Commercial (Advanced):** Adds `Commercial DSCR >= 1.25x`, facility structuring, risk-based pricing (`Cost of Funds + EL Spread + Capital Charge + Margin`), 3-scenario revenue/rate stress matrix, and **Credit Committee Escalation** (`>$250,000` or `>=2` deviations).
- **Governance Controls:** `Devil's Advocate Underwriter`, `Credit Committee Voting`, mandatory reason notes on declines, `Checker: Approve & Disburse` (must differ from Maker), and `Auto-Decide (STP)`.

### D. Sole Administrator (`ADMIN`)
- **Staff Onboarding & Profile Control:** Approve/Reject pending Loan Officer & Underwriter registrations; remove inactive/bad profiles and handle reactivation requests (`intellicreditai.support@gmail.com`).
- **Telemetry & Model Monitoring:** Live JVM heap/uptime, Risk Microservice status, ML Model Monitoring & Drift Control (`totalDecisionsLogged`, approval rate, average PD, drift status), Policy Vault publishing, and `Reset Non-Admin Data`.

---

## 5. Core API Endpoints Reference

| Domain | Endpoints |
| :--- | :--- |
| **Auth & Profile** | `POST /api/auth/send-register-otp`, `POST /api/auth/register`, `POST /api/auth/register-staff`, `POST /api/auth/login`, `POST /api/auth/forgot-password`, `POST /api/auth/reset-password`, `POST /api/auth/refresh`, `POST /api/auth/logout`, `GET /api/auth/me`, `PATCH /api/auth/me` |
| **Loans & Appraisal** | `POST /api/loans/simulate`, `POST /api/loans`, `GET /api/loans/my`, `GET /api/loans`, `GET /api/loans/{id}`, `PATCH /api/loans/{id}/assign`, `PATCH /api/loans/{id}/decision`, `POST /api/loans/{id}/auto-decision`, `POST /api/loans/{id}/submit-documents`, `GET/POST /api/loans/{id}/appraisal`, `GET/POST /api/loans/{id}/underwriter-workbench`, `POST /api/loans/evaluate-structured` |
| **Lifecycle, Consent & Grievance** | `GET /api/loans/{id}/lifecycle`, `POST /api/loans/{id}/accept-sanction`, `POST /api/loans/{id}/disbursement/initiate`, `POST /api/loans/{id}/disbursement/approve`, `POST /api/loans/{id}/emandate`, `POST /api/loans/{id}/payments`, `POST /api/loans/{id}/cooling-off-exit`, `POST /api/loans/{id}/kyc-aml`, `POST /api/loans/{id}/committee/vote`, `POST /api/loans/{id}/document-forensics`, `POST /api/loans/{id}/co-applicants`, `POST /api/loans/{id}/collections`, `GET/POST /api/consents`, `PATCH /api/consents/{id}/withdraw`, `GET/POST /api/grievances`, `PATCH /api/grievances/{id}/resolve` |
| **AI, ML & Lab** | `POST /api/ai/loans/{id}/analyze/stream`, `POST /api/ai/policies/ask`, `POST /api/ai/credit-coach`, `POST /api/ai/statement-insights`, `POST /api/ai/ml-whatif`, `POST /api/ai/nlp-risk`, `GET /api/ai/market-rates`, `POST /api/loans/time-machine`, `GET /api/loans/{id}/devils-advocate`, `GET /api/loans/{id}/evidence-memo`, `GET /api/loans/{id}/path-to-approval`, `POST /api/loans/cashflow-heartbeat`, `POST /api/loans/{id}/money-trail`, `POST /api/loans/{id}/voice-guide` |
| **Admin & Monitoring** | `GET /api/admin/users`, `GET /api/admin/pending-staff`, `PATCH /api/admin/users/{id}/approve`, `PATCH /api/admin/users/{id}/reject`, `PATCH /api/admin/users/{id}/remove`, `POST /api/admin/users`, `GET /api/admin/telemetry`, `GET /api/admin/model-monitoring`, `POST /api/admin/reset-data` |

---

## 6. Local Development & CI/CD

### Run Locally with Docker Compose
```bash
docker compose up --build
```
- **Frontend:** `http://localhost:5173` (or `npm run dev` inside `Frontend/`)
- **Backend API:** `http://localhost:8080` (`mvn spring-boot:run` inside `Backend/`)
- **Python ML Service:** `http://localhost:8000` (`uvicorn main:app --reload` inside `MlService/`)
- **GraphQL Risk Service:** `http://localhost:8082`

### Automated Testing & CI/CD
Every push to `main` runs **GitHub Actions** (`.github/workflows/ci-cd.yml`):
1. **Python ML Tests:** `pytest` in `MlService/` (`test_main.py`)
2. **Java Backend Build & Tests:** `mvn -B verify` in `Backend/` (unit + integration tests covering `CreditAppraisalEngine`, `UnderwriterDecisionEngine`, `LoanLifecycleService`, `StructuredCreditEvaluationService`, `CreditIntelligenceLabService`, `AuthService`, `LoanIntegrationTest`)
3. **Frontend Build:** `npm ci && npm run build` in `Frontend/`
4. **Auto-Deploy:** Vercel builds and deploys `Frontend/`; Render builds and deploys `Backend/`, `MlService/`, and `RiskService/`.
