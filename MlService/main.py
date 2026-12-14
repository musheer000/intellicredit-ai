"""IntelliCredit AI — Python ML Credit Intelligence & Explainable PD Microservice."""

from typing import Dict, List, Literal
import numpy as np
from fastapi import FastAPI
from pydantic import BaseModel, Field
from sklearn.ensemble import IsolationForest
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import roc_auc_score
from sklearn.pipeline import Pipeline
from sklearn.preprocessing import StandardScaler

LOAN_TYPE_RISK: Dict[str, float] = {
    "HOME": 0.15,
    "EDUCATION": 0.25,
    "AUTO": 0.35,
    "PERSONAL": 0.65,
    "BUSINESS": 0.55,
}

FEATURE_NAMES = [
    "credit_score",
    "dti_ratio",
    "loan_to_income",
    "log_amount",
    "tenure_months",
    "loan_type_risk",
]

FEATURE_LABELS = {
    "credit_score": "Credit Score",
    "dti_ratio": "Debt-to-Income Ratio",
    "loan_to_income": "Loan-to-Income Ratio",
    "log_amount": "Requested Principal (Log)",
    "tenure_months": "Repayment Tenure",
    "loan_type_risk": "Product Type Risk",
}


class LoanMlRequest(BaseModel):
    amount: float = Field(..., gt=0)
    tenureMonths: int = Field(..., ge=3, le=480)
    annualIncome: float = Field(..., gt=0)
    creditScore: int = Field(..., ge=300, le=900)
    debtToIncomeRatio: float = Field(..., ge=0, le=100)
    loanType: str = Field(default="PERSONAL")


class FeatureContribution(BaseModel):
    feature: str
    label: str
    logOddsImpact: float
    direction: Literal["INCREASES_RISK", "REDUCES_RISK"]


class StressScenario(BaseModel):
    scenario: str
    incomeShockPct: float
    dtiShockPct: float
    stressedPdPct: float
    expectedLossAmount: float
    grade: str


class AnomalyResult(BaseModel):
    isAnomaly: bool
    anomalyScore: float
    reason: str


class LoanMlResponse(BaseModel):
    source: str = "python-ml-service"
    modelVersion: str
    trainingAuc: float
    mlProbabilityOfDefault: float
    mlCreditGrade: str
    recommendedDecision: str
    featureContributions: List[FeatureContribution]
    stressTestScenarios: List[StressScenario]
    anomaly: AnomalyResult


def _build_feature_vector(req: LoanMlRequest, income_mult: float = 1.0, dti_add: float = 0.0) -> np.ndarray:
    adj_income = max(req.annualIncome * income_mult, 1.0)
    adj_dti = min(max(req.debtToIncomeRatio + dti_add, 0.0), 100.0)
    lti = min(req.amount / adj_income, 10.0)
    type_risk = LOAN_TYPE_RISK.get(req.loanType.upper(), 0.50)
    return np.array(
        [
            float(req.creditScore),
            float(adj_dti),
            float(lti),
            float(np.log1p(req.amount)),
            float(req.tenureMonths),
            float(type_risk),
        ],
        dtype=float,
    )


def _train_models():
    rng = np.random.default_rng(42)
    n = 2500
    credit_score = rng.normal(690, 75, n).clip(350, 880)
    dti_ratio = rng.gamma(3.2, 8.5, n).clip(2, 85)
    annual_income = rng.lognormal(mean=11.1, sigma=0.55, size=n).clip(15000, 1200000)
    amount = (annual_income * rng.uniform(0.15, 2.2, n)).clip(1000, 1500000)
    tenure_months = rng.choice([12, 24, 36, 48, 60, 120, 240], size=n)
    type_risk = rng.choice(list(LOAN_TYPE_RISK.values()), size=n)
    lti = (amount / annual_income).clip(0, 10)

    X = np.column_stack([credit_score, dti_ratio, lti, np.log1p(amount), tenure_months, type_risk])
    logits = (
        -0.014 * (credit_score - 680)
        + 0.052 * (dti_ratio - 28)
        + 0.95 * (lti - 0.8)
        + 1.35 * (type_risk - 0.35)
        - 0.85
    )
    probs = 1.0 / (1.0 + np.exp(-logits))
    y = rng.binomial(1, probs)

    pd_pipeline = Pipeline(
        [
            ("scaler", StandardScaler()),
            ("clf", LogisticRegression(max_iter=500, random_state=42)),
        ]
    )
    pd_pipeline.fit(X, y)
    auc = float(roc_auc_score(y, pd_pipeline.predict_proba(X)[:, 1]))

    iso_forest = IsolationForest(contamination=0.04, random_state=42)
    iso_forest.fit(X)
    return pd_pipeline, iso_forest, round(auc, 4)


PD_PIPELINE, ISO_FOREST, TRAINING_AUC = _train_models()
MODEL_VERSION = "logreg-iforest-v1.0"

app = FastAPI(title="IntelliCredit Python ML Service", version="1.0.0")


def _pd_to_grade(pd_pct: float) -> str:
    if pd_pct < 2.0:
        return "AAA"
    if pd_pct < 5.0:
        return "AA"
    if pd_pct < 10.0:
        return "A"
    if pd_pct < 18.0:
        return "BBB"
    if pd_pct < 30.0:
        return "BB"
    return "B/CCC"


def _predict_pd_pct(vec: np.ndarray) -> float:
    prob = float(PD_PIPELINE.predict_proba(vec.reshape(1, -1))[0, 1])
    return round(min(max(prob * 100.0, 0.1), 99.9), 2)


def _explain_features(vec: np.ndarray) -> List[FeatureContribution]:
    scaler: StandardScaler = PD_PIPELINE.named_steps["scaler"]
    clf: LogisticRegression = PD_PIPELINE.named_steps["clf"]
    z = (vec - scaler.mean_) / scaler.scale_
    impacts = clf.coef_[0] * z
    contributions = [
        FeatureContribution(
            feature=name,
            label=FEATURE_LABELS[name],
            logOddsImpact=round(float(val), 3),
            direction="INCREASES_RISK" if val >= 0 else "REDUCES_RISK",
        )
        for name, val in zip(FEATURE_NAMES, impacts)
    ]
    contributions.sort(key=lambda c: abs(c.logOddsImpact), reverse=True)
    return contributions


def _run_anomaly(vec: np.ndarray, req: LoanMlRequest) -> AnomalyResult:
    pred = int(ISO_FOREST.predict(vec.reshape(1, -1))[0])
    score = round(float(ISO_FOREST.decision_function(vec.reshape(1, -1))[0]), 4)
    is_anomaly = pred == -1
    if not is_anomaly:
        reason = "Borrower profile sits within normal historical credit distribution."
    elif req.amount / max(req.annualIncome, 1.0) > 3.0:
        reason = "Out-of-distribution Loan-to-Income leverage detected."
    elif req.debtToIncomeRatio > 55:
        reason = "Extreme Debt-to-Income concentration compared to baseline."
    else:
        reason = "Unusual combination of score, principal, and tenure flagged by IsolationForest."
    return AnomalyResult(isAnomaly=is_anomaly, anomalyScore=score, reason=reason)


@app.get("/health")
def health():
    return {
        "status": "UP",
        "service": "intellicredit-ml-service",
        "modelVersion": MODEL_VERSION,
        "trainingAuc": TRAINING_AUC,
    }


@app.post("/ml/predict-pd", response_model=LoanMlResponse)
def predict_pd(req: LoanMlRequest):
    base_vec = _build_feature_vector(req)
    base_pd = _predict_pd_pct(base_vec)
    grade = _pd_to_grade(base_pd)
    decision = "APPROVE" if base_pd < 12.0 else ("MANUAL_REVIEW" if base_pd < 28.0 else "DECLINE")

    scenarios_spec = [
        ("Base Case", 1.0, 0.0, 0.0),
        ("Mild Recession (+150bps / -15% Income)", 0.85, 6.0, -15.0),
        ("Severe Stagflation (+350bps / -30% Income)", 0.70, 14.0, -30.0),
    ]
    stress_results: List[StressScenario] = []
    lgd = 0.45
    for name, inc_mult, dti_add, inc_shock_pct in scenarios_spec:
        s_vec = _build_feature_vector(req, income_mult=inc_mult, dti_add=dti_add)
        s_pd = _predict_pd_pct(s_vec)
        el = round(req.amount * (s_pd / 100.0) * lgd, 2)
        stress_results.append(
            StressScenario(
                scenario=name,
                incomeShockPct=inc_shock_pct,
                dtiShockPct=dti_add,
                stressedPdPct=s_pd,
                expectedLossAmount=el,
                grade=_pd_to_grade(s_pd),
            )
        )

    return LoanMlResponse(
        modelVersion=MODEL_VERSION,
        trainingAuc=TRAINING_AUC,
        mlProbabilityOfDefault=base_pd,
        mlCreditGrade=grade,
        recommendedDecision=decision,
        featureContributions=_explain_features(base_vec),
        stressTestScenarios=stress_results,
        anomaly=_run_anomaly(base_vec, req),
    )
