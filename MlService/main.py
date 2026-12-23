"""IntelliCredit AI — Python ML Credit Intelligence & Explainable PD Microservice."""

import re
from typing import Dict, List, Literal
import numpy as np
from fastapi import FastAPI
from pydantic import BaseModel, Field
from sklearn.ensemble import GradientBoostingClassifier, IsolationForest, RandomForestClassifier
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

    gb_clf = GradientBoostingClassifier(n_estimators=80, max_depth=3, learning_rate=0.08, random_state=42)
    gb_clf.fit(X, y)

    rf_clf = RandomForestClassifier(n_estimators=60, max_depth=6, random_state=42)
    rf_clf.fit(X, y)

    iso_forest = IsolationForest(contamination=0.04, random_state=42)
    iso_forest.fit(X)
    return pd_pipeline, gb_clf, rf_clf, iso_forest, round(auc, 4)


PD_PIPELINE, GB_CLF, RF_CLF, ISO_FOREST, TRAINING_AUC = _train_models()
MODEL_VERSION = "ensemble-gbdt-rf-logreg-v2.0"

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
    x2 = vec.reshape(1, -1)
    p_lr = float(PD_PIPELINE.predict_proba(x2)[0, 1])
    p_gb = float(GB_CLF.predict_proba(x2)[0, 1])
    p_rf = float(RF_CLF.predict_proba(x2)[0, 1])
    blended = 0.50 * p_lr + 0.30 * p_gb + 0.20 * p_rf
    return round(min(max(blended * 100.0, 0.1), 99.9), 2)


def _model_breakdown(vec: np.ndarray) -> Dict[str, float]:
    x2 = vec.reshape(1, -1)
    lr = round(float(PD_PIPELINE.predict_proba(x2)[0, 1]) * 100.0, 2)
    gb = round(float(GB_CLF.predict_proba(x2)[0, 1]) * 100.0, 2)
    rf = round(float(RF_CLF.predict_proba(x2)[0, 1]) * 100.0, 2)
    spread = round(max(lr, gb, rf) - min(lr, gb, rf), 2)
    return {
        "logisticRegressionPdPct": lr,
        "gradientBoostingPdPct": gb,
        "randomForestPdPct": rf,
        "ensembleConfidencePct": round(max(50.0, 100.0 - spread * 1.5), 1),
    }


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


class CreditCoachRequest(LoanMlRequest):
    scoreBoost: int = Field(default=40, ge=0, le=200)
    dtiReductionPct: float = Field(default=8.0, ge=0.0, le=50.0)
    incomeGrowthPct: float = Field(default=10.0, ge=0.0, le=100.0)


@app.post("/ml/credit-coach")
def credit_coach(req: CreditCoachRequest):
    base_vec = _build_feature_vector(req)
    base_pd = _predict_pd_pct(base_vec)

    improved_req = LoanMlRequest(
        amount=req.amount,
        tenureMonths=req.tenureMonths,
        annualIncome=req.annualIncome * (1.0 + req.incomeGrowthPct / 100.0),
        creditScore=min(900, req.creditScore + req.scoreBoost),
        debtToIncomeRatio=max(2.0, req.debtToIncomeRatio - req.dtiReductionPct),
        loanType=req.loanType,
    )
    opt_vec = _build_feature_vector(improved_req)
    opt_pd = _predict_pd_pct(opt_vec)
    pd_drop = round(max(0.0, base_pd - opt_pd), 2)

    actions = []
    if req.debtToIncomeRatio > 35:
        actions.append(f"Reduce revolving monthly obligations by {req.dtiReductionPct:.0f}% to lower FOIR/DTI below prudent 35%.")
    if req.creditScore < 750:
        actions.append(f"Targeting +{req.scoreBoost} CIBIL/credit points unlocks Prime APR tiering and cuts default probability.")
    actions.append("Upload 3 months of salary slips or GST filings to boost automated income verification confidence.")

    return {
        "source": "python-ml-coach",
        "currentPdPct": base_pd,
        "currentGrade": _pd_to_grade(base_pd),
        "optimizedPdPct": opt_pd,
        "optimizedGrade": _pd_to_grade(opt_pd),
        "pdImprovementPct": pd_drop,
        "estimatedAprSavingsPct": round(min(4.5, pd_drop * 0.28), 2),
        "actionPlan": actions,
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


class UnderwriterDeepDiveRequest(LoanMlRequest):
    ebitdaUsd: float = Field(default=50000.0, ge=0)
    annualDebtServiceUsd: float = Field(default=15000.0, gt=0)
    gstTurnoverUsd: float = Field(default=150000.0, ge=0)
    bankCreditsUsd: float = Field(default=148000.0, ge=0)
    itrIncomeUsd: float = Field(default=147000.0, ge=0)
    collateralMarketValueUsd: float = Field(default=60000.0, ge=0)
    lgdPct: float = Field(default=45.0, ge=5, le=95)


@app.post("/ml/underwriter-deep-dive")
def underwriter_deep_dive(req: UnderwriterDeepDiveRequest):
    base_vec = _build_feature_vector(req)
    base_pd = _predict_pd_pct(base_vec)
    anomaly = _run_anomaly(base_vec, req)

    # Forensic earnings variance (GST vs Bank vs ITR)
    rev_max = max(req.gstTurnoverUsd, req.bankCreditsUsd, req.itrIncomeUsd, 1.0)
    rev_min = min(req.gstTurnoverUsd, req.bankCreditsUsd, req.itrIncomeUsd)
    earnings_variance_pct = round(((rev_max - rev_min) / rev_max) * 100.0, 2)

    forensic_signals = []
    if earnings_variance_pct > 15.0:
        forensic_signals.append(f"Circular trading / round-tripping alert: {earnings_variance_pct}% GST-Bank-ITR divergence.")
    if anomaly.isAnomaly:
        forensic_signals.append(f"IsolationForest out-of-distribution anomaly (score={anomaly.anomalyScore:.3f}): {anomaly.reason}")
    if req.debtToIncomeRatio > 45.0:
        forensic_signals.append(f"Elevated FOIR/DTI ({req.debtToIncomeRatio:.1f}%) breaches prudent 45% threshold.")
    if not forensic_signals:
        forensic_signals.append("No forensic anomalies or circular trading flags detected by ML ensemble.")

    # Risk-based pricing components (%)
    cost_of_funds = 6.50
    el_spread = round((base_pd / 100.0) * (req.lgdPct / 100.0) * 100.0, 2)
    capital_charge = round(0.85 + (0.35 if base_pd > 5.0 else 0.0), 2)
    target_margin = 1.75
    recommended_apr = round(cost_of_funds + el_spread + capital_charge + target_margin, 2)

    # 3-Scenario DSCR & PD stress tests
    stress_matrix = []
    specs = [
        ("Base Case", 1.0, 0.0, 0.0),
        ("Revenue Shock (-20% Rev / +200bps)", 0.80, 6.5, 0.02),
        ("Severe Stagflation (-30% Rev / +350bps)", 0.70, 12.0, 0.035),
    ]
    for label, rev_mult, dti_add, rate_shock in specs:
        s_vec = _build_feature_vector(req, income_mult=rev_mult, dti_add=dti_add)
        s_pd = _predict_pd_pct(s_vec)
        stressed_ebitda = req.ebitdaUsd * rev_mult
        stressed_debt_service = req.annualDebtServiceUsd + (req.amount * rate_shock)
        stressed_dscr = round(stressed_ebitda / max(stressed_debt_service, 1.0), 2)
        stress_matrix.append({
            "scenario": label,
            "stressedDscr": stressed_dscr,
            "stressedPdPct": s_pd,
            "grade": _pd_to_grade(s_pd),
            "passesDscr": stressed_dscr >= 1.15,
        })

    return {
        "source": "python-ml-underwriter-ensemble",
        "modelVersion": MODEL_VERSION,
        "trainingAuc": TRAINING_AUC,
        "basePdPct": base_pd,
        "mlCreditGrade": _pd_to_grade(base_pd),
        "earningsVariancePct": earnings_variance_pct,
        "forensicSignals": forensic_signals,
        "featureContributions": [fc.model_dump() for fc in _explain_features(base_vec)],
        "pricingBreakdown": {
            "costOfFundsPct": cost_of_funds,
            "expectedLossSpreadPct": el_spread,
            "capitalChargePct": capital_charge,
            "targetMarginPct": target_margin,
            "riskAdjustedAprPct": recommended_apr,
        },
        "stressMatrix": stress_matrix,
        "modelBreakdown": _model_breakdown(base_vec),
        "anomaly": anomaly.model_dump(),
    }


class DocumentNlpRequest(BaseModel):
    documentText: str = Field(..., min_length=5)


@app.post("/ml/counterfactual-whatif")
def counterfactual_whatif(req: LoanMlRequest):
    base_vec = _build_feature_vector(req)
    base_pd = _predict_pd_pct(base_vec)
    breakdown = _model_breakdown(base_vec)

    scenarios = []
    specs = [
        ("Boost Credit Score (+50 pts)", min(900, req.creditScore + 50), req.debtToIncomeRatio, req.amount, req.tenureMonths),
        ("Lower DTI (-8% obligations)", req.creditScore, max(2.0, req.debtToIncomeRatio - 8.0), req.amount, req.tenureMonths),
        ("Reduce Principal (-20%) & +12m", req.creditScore, max(2.0, req.debtToIncomeRatio * 0.80), req.amount * 0.80, min(360, req.tenureMonths + 12)),
    ]
    for label, sc, dti, amt, ten in specs:
        alt_req = LoanMlRequest(
            amount=amt, tenureMonths=ten, annualIncome=req.annualIncome,
            creditScore=sc, debtToIncomeRatio=dti, loanType=req.loanType
        )
        alt_pd = _predict_pd_pct(_build_feature_vector(alt_req))
        scenarios.append({
            "action": label,
            "newPdPct": alt_pd,
            "pdDeltaPct": round(alt_pd - base_pd, 2),
            "newGrade": _pd_to_grade(alt_pd),
        })

    return {
        "source": "python-ml-ensemble-whatif",
        "modelVersion": MODEL_VERSION,
        "basePdPct": base_pd,
        "baseGrade": _pd_to_grade(base_pd),
        "modelBreakdown": breakdown,
        "whatIfScenarios": scenarios,
    }


@app.post("/ml/document-nlp-risk")
def document_nlp_risk(req: DocumentNlpRequest):
    txt = req.documentText
    low = txt.lower()
    neg_terms = [w for w in ["bounce", "overdue", "default", "npa", "dishonour", "penalty", "late", "write-off"] if w in low]
    pos_terms = [w for w in ["verified", "audited", "gstin", "gstr", "itr", "collateral", "zero late", "on-time", "salary"] if w in low]
    gstins = re.findall(r"\b\d{2}[A-Z]{5}\d{4}[A-Z][A-Z\d]Z[A-Z\d]\b", txt.upper())
    numbers = [float(n.replace(",", "")) for n in re.findall(r"\b\d[\d,]{2,}\b", txt)]
    peak_figure = max(numbers) if numbers else 0.0

    risk_score = min(100, max(5, 22 + len(neg_terms) * 18 - len(pos_terms) * 6))
    verdict = "HIGH_NLP_RISK" if risk_score >= 60 else ("REVIEW_REQUIRED" if risk_score >= 35 else "CLEAR_VERIFIED")
    return {
        "source": "python-nlp-risk-extractor",
        "nlpRiskScore": risk_score,
        "verdict": verdict,
        "positiveSignals": pos_terms,
        "negativeSignals": neg_terms,
        "detectedGstins": gstins,
        "detectedPeakFigure": peak_figure,
    }
