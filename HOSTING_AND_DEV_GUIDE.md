# IntelliCredit AI — Free Hosting & Future Development Guide

## 1. Free Cloud PaaS Hosting (Vercel / Netlify + Render + Free MySQL / Redis / Kafka)

### Step 1: Free Cloud Databases & Messaging
1. **Free MySQL:** Create a free MySQL database on **Aiven for MySQL** (or **TiDB Cloud Serverless**, MySQL 8 compatible). Copy your JDBC URL (`jdbc:mysql://<host>:<port>/<db>?sslMode=REQUIRED`), username, and password.
2. **Free Redis:** Create a free Redis database on **Upstash** (`REDIS_HOST`, `REDIS_PORT`).
3. **Free Apache Kafka:** Create a free Kafka cluster on **Aiven for Apache Kafka** (or **Upstash Kafka**).

### Step 2: Free Backend & Risk Microservice Hosting (Render)
1. Push `D:\IntelliCredit AI` to **GitHub**.
2. Go to **Render** -> **New Blueprint** -> select your GitHub repo. Render automatically reads [render.yaml](file:///D:/IntelliCredit%20AI/render.yaml) and creates:
   - `intellicredit-backend` (`Backend/Dockerfile`)
   - `intellicredit-risk-service` (`RiskService/Dockerfile`)
3. Paste your MySQL, Redis, Kafka, and `CORS_ALLOWED_ORIGINS` (your Vercel/Netlify URL) into Render's environment variables.

### Step 3: Free Frontend Hosting (Vercel or Netlify)
- **Vercel:** Import your GitHub repo in Vercel -> set **Root Directory** to `Frontend` -> Deploy! Vercel uses [Frontend/vercel.json](file:///D:/IntelliCredit%20AI/Frontend/vercel.json) to proxy `/api/*` and `/graphql` to your Render services.
- **Netlify:** Import your GitHub repo in Netlify -> Netlify reads [Frontend/netlify.toml](file:///D:/IntelliCredit%20AI/Frontend/netlify.toml) (`base = "Frontend"`, `publish = "dist"`) and proxies `/api/*` and `/graphql` automatically.
*(Note: If your Render service URLs differ from `intellicredit-backend.onrender.com` / `intellicredit-risk-service.onrender.com`, update those 2 URLs in `vercel.json` / `netlify.toml`.)*

---

## 2. All-in-One Free VM Alternative (Oracle Cloud Always Free)
Oracle Cloud Always Free gives up to **4 ARM64 OCPUs + 24 GB RAM + 200 GB disk** at **$0/month**, which runs all containers (`MySQL`, `Redis`, `Kafka`, `Ollama`, `Backend`, `RiskService`, `Frontend`) via [docker-compose.prod.yml](file:///D:/IntelliCredit%20AI/docker-compose.prod.yml):
```bash
docker compose -f docker-compose.prod.yml up -d --build
docker exec -it intellicredit-ollama ollama pull llama3.2
docker exec -it intellicredit-ollama ollama pull nomic-embed-text
```

---

## 3. Where to Make Changes & Add New Features Easily

| What You Want to Change / Add | Exact File / Folder |
|---|---|
| **Add a new REST endpoint** | `Backend/src/main/java/com/intellicredit/controller/` (`LoanController.java`, `AiController.java`, `AdminController.java`) |
| **Add a new Quantitative / AI Algorithm** | `Backend/src/main/java/com/intellicredit/service/` (`CreditScoringEngine.java`, `FraudDetectionEngine.java`, `AmortizationEngine.java`, `ExpectedLossEngine.java`, `AiCreditService.java`) |
| **Change Auth, JWT, SSRF, or RBAC rules** | `Backend/src/main/java/com/intellicredit/security/` (`SecurityConfig.java`, `JwtService.java`, `SsrfGuard.java`) |
| **Add a Database Table / Column** | `Backend/src/main/java/com/intellicredit/domain/` + `repository/` |
| **Add a GraphQL Query or Microservice Rule** | `RiskService/src/main/resources/graphql/schema.graphqls` + `RiskGraphQlController.java` |
| **Change UI Design, Theme, or Fonts** | `Frontend/src/index.css` & `Frontend/index.html` |
| **Add UI Screens, Buttons, or API Calls** | `Frontend/src/App.jsx` & `Frontend/src/api.js` |
