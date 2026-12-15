# IntelliCredit AI — Team Walkthrough & Feature Guide (With Live Examples)

**Live Website:** https://intellicredit-ai-psi.vercel.app  
**GitHub Repo:** https://github.com/musheer000/intellicredit-ai  

This guide is written for **you and your teammates** to understand what every feature in **IntelliCredit AI** does and how to test the complete banking workflow step by step across all **4 roles**.

---

## 1. Quick Start for Teammates

- **1-Click Demo Login (Password for all: `Password123!`):**
  - **Applicant:** `applicant@intellicredit.ai`
  - **Loan Officer:** `officer@intellicredit.ai`
  - **Underwriter:** `underwriter@intellicredit.ai`
  - **Admin:** `admin@intellicredit.ai`
- **Top-Bar Controls:**
  - **`$ USD` / `₹ INR`:** Switches all amounts across the dashboard between Dollars (`$`) and Indian Rupees (`₹` in Lakhs/Crores at `1 USD = ₹84`).
  - **`☀ Light` / `☾ Dark`:** Switches theme.
- **Note on First Load:** Free-tier Render servers sleep after 15 minutes of inactivity. If the first login takes ~1–2 minutes, wait once for the backend to wake up—after that, every click responds in 1–3 seconds.

---

## 2. Sample Loan Data to Enter (Verified Live Example)

Log in as **Applicant** (`applicant@intellicredit.ai`) and enter these exact values in **Credit Application**:

| Field | Example Value to Enter | Meaning |
|---|---|---|
| **Loan Purpose** | `SME Equipment Expansion` | Used by PSL & ML product-risk classifier |
| **Requested Amount** | `45000` | `$45,000` (or `₹37,80,000` in INR mode) |
| **Term (Months)** | `36` | 3-year repayment tenure |
| **Annual Income** | `125000` | `$125,000` (`₹1,05,00,000` in INR mode) |
| **Credit Score** | `765` | Prime CIBIL / FICO tier (`750+`) |
| **Financial Statements** | `Verified annual gross income $125,000. Existing monthly debt $950. Zero late payments in 6 years.` | Scanned by Fraud Shield & AI Brief |

---

## 3. Step-by-Step Walkthrough by Role

### Role 1: Applicant (`applicant@intellicredit.ai`) — Simulate, Ask Policy & Submit

1. **Instant Eligibility Preview (Live while typing):**
   - Immediately calculates estimated monthly EMI and DTI% before you even click a button.
2. **Click `Simulate Schedule & Stress Test`:**
   - **Java Amortization Engine:** Shows `EMI = $1,374.09/mo` (`₹1,15,424/mo`), `APR = 6.25%`, `Passes Stress Test (+200bps) = True`, and a year-by-year Principal vs. Interest bar chart.
   - **GraphQL Risk Microservice (`5,000`-Trial Monte Carlo):** Shows Probability of Default (`PD`), Expected Loss (`ECL`), `99%` VaR, and `RAROC`.
   - **Python ML Preview (`python-ml-service`):** Calls FastAPI + scikit-learn (`logreg-iforest-v1.0`) and returns `ML PD = 6.17%`, `Grade = A`, `Verdict = APPROVE`.
3. **Ask `Credit Policy Copilot` (RAG):**
   - Ask: `What is the minimum credit score and DTI policy?`
   - Returns policy guidance with verified internal citations: `POL-CR-101`, `POL-DTI-204`, `POL-KYC-309`.
4. **Click `Submit Application`:**
   - Uses an `Idempotency-Key` so double-clicks never create duplicate loans.
   - Creates the loan (e.g. `Loan #4`): `CreditIndex = 89/100`, `Grade = AAA`, `Fraud = CLEAR`, `Status = SUBMITTED`.
   - You can also click `Inspect` on your loan or `Withdraw` (`CANCELLED`).

---

### Role 2: Loan Officer (`officer@intellicredit.ai`) — Triage, Assign & AI Brief

1. **Open the `Underwriting Desk` table:**
   - Shows all submitted applications with Credit Index, Risk Shield fraud score, Tier & APR, DTI%, and Status filter.
2. **Assign the Loan:**
   - Assigns the application to `Priya Nair (Loan Officer)` -> Status changes from `SUBMITTED` to `UNDER_REVIEW` and publishes an event to **Aiven Kafka**.
3. **Click `AI Brief`:**
   - Generates an **Executive Underwriting Brief** summarizing the borrower's income, debt profile, and extracted financial statement highlights.
4. **Watch `Live Desk Activity`:**
   - Real-time SSE feed displays live events (`LOAN_SUBMITTED`, `OFFICER_ASSIGNED`, `LOAN_DECISION`) as they flow through Kafka.

---

### Role 3: Underwriter (`underwriter@intellicredit.ai`) — Deep Risk, ML, RBI KFS & Decision

Click **`Inspect`** on `Loan #4` to open the **Underwriting Dossier**:

1. **Basel III Monte Carlo Credit Risk (`1,000` Trials):**
   - Example output: `PD = 0.60%` • `Expected Loss (ECL) = $108.00` • `99% Credit VaR = $108.00` • `CAPITAL_EFFICIENT`.
2. **ML Credit Intelligence & Macro Stress Test (`Python FastAPI` + `Java Fallback`):**
   - Shows `source = python-ml-service` (`logreg-iforest-v1.0`, AUC `0.7963`), `ML PD = 6.57%` (`Grade A`), `IsolationForest` anomaly check (`isAnomaly = false`), top log-odds drivers (Credit Score `-0.998`, DTI `-0.764`, Loan-to-Income `-0.757`), and 3 macro scenarios:
     - **Base Case:** `6.57%` PD (`A`) — `$1,330.43` Expected Loss
     - **Mild Recession (`+150bps / -15% Income`):** `9.31%` PD (`A`) — `$1,885.28` Expected Loss
     - **Severe Stagflation (`+350bps / -30% Income`):** `14.6%` PD (`BBB`) — `$2,956.50` Expected Loss
3. **RBI Key Fact Statement (KFS) & Indian Standards:**
   - **CIBIL Band:** `CIBIL Prime (750-900)`
   - **RBI FOIR Check:** `13.24%` (`<= 50%` RBI limit — PASS)
   - **Priority Sector Lending (PSL):** `PSL_MSME`
   - **INR (`₹`) Breakdown:** Principal `₹37,80,000` • EMI `₹1,15,423.59/mo` • Fee (1%) `₹37,800` + GST (18%) `₹6,804` • Net Disbursal `₹37,35,396` • Cooling-Off: `3 days` • Nodal Officer disclosed.
   - Click **`Download KFS`** to save a `.txt` KFS dossier or **`Print Dossier`** for PDF/print.
4. **Smart Counter-Offer & Eligibility Optimizer:**
   - Computes 3 restructuring options (`Right-Sized Principal`, `Extended Tenure`, `Hybrid Restructure`) targeting `<= 40%` FOIR, with a 1-click **`Apply to Form`** button.
5. **Make Decision (`Auto-Underwrite` or Manual):**
   - Clicking **`Auto-Underwrite`** runs Straight-Through Processing (STP): `Status = APPROVED` (`STP Auto-Approved: CreditIndex=89 (AAA), Fraud=CLEAR, StressedDTI=13.6% (<=43%), RAROC=27.6% (CAPITAL_EFFICIENT) [POL-CR-101, POL-DTI-204]`).
   - **Compliance & Activity Ledger** records all `5` immutable audit steps (`LOAN_SUBMITTED -> DOCUMENT_VERIFICATION_PROCESSED -> OFFICER_ASSIGNED -> AI_ANALYSIS_COMPLETED -> STATUS_UPDATED_APPROVED`).

---

### Role 4: Admin (`admin@intellicredit.ai`) — Portfolio Analytics, Telemetry & Governance

1. **Portfolio KPIs & Risk Mix:**
   - Tracks Total Portfolio, Sanctioned count, Under Review count, Average Portfolio Score, Sanctioned Volume (`$45,000` / `₹37,80,000`), and Tier/Fraud distribution badges.
2. **GraphQL CQRS Risk Snapshot:**
   - Displays live Kafka-ingested metrics from `intellicredit-risk-service`: `Events Ingested`, `Loans Tracked`, `Approved`, `Declined`, and `Fraud Alerts`.
3. **System Telemetry (`/api/v1/admin/telemetry`):**
   - Shows `Risk Microservice: ONLINE`, `Java 21.0.13.1`, JVM Heap usage (`MB`), uptime, and Micrometer counters.
4. **Team & Policy Management:**
   - Create new `LOAN_OFFICER`, `UNDERWRITER`, or `ADMIN` accounts, publish new internal credit policies to the RAG Policy Vault, and click **`Export CSV`** to download the loan portfolio.

---

## 4. Extra Test Scenarios for Your Team to Try

- **Borderline / High-FOIR Test (Triggers Stress Warning & Counter-Offer):**  
  Enter Purpose `Personal Debt Consolidation`, Amount `120000`, Term `24`, Annual Income `60000`, Credit Score `660` -> observe `STRESS DTI > 43%` warning and how the **Smart Counter-Offer Optimizer** lowers principal or extends tenure to bring FOIR back `<= 40%`.
- **Indian KYC Validation API (`POST /api/loans/indian-compliance-check`):**  
  Validates PAN regex (`ABCDE1234F` -> `ABXXXX234F`) and 12-digit Aadhaar Verhoeff checksum (`999941057058` -> `XXXX-XXXX-7058`, `CKYC_VERIFIED_EKYC_READY`).
- **Security & Sign-Out Check:**  
  Clicking **`Sign Out`** revokes the JWT in Upstash Redis so old tokens are rejected with `HTTP 401`.
