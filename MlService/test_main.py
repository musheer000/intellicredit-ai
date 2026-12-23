from fastapi.testclient import TestClient
from main import app

client = TestClient(app)


def test_health_endpoint():
    res = client.get("/health")
    assert res.status_code == 200
    body = res.json()
    assert body["status"] == "UP"
    assert body["trainingAuc"] > 0.75


def test_predict_pd_prime_borrower():
    res = client.post(
        "/ml/predict-pd",
        json={
            "amount": 25000,
            "tenureMonths": 36,
            "annualIncome": 140000,
            "creditScore": 790,
            "debtToIncomeRatio": 14.0,
            "loanType": "HOME",
        },
    )
    assert res.status_code == 200
    data = res.json()
    assert data["source"] == "python-ml-service"
    assert data["mlProbabilityOfDefault"] < 15.0
    assert data["recommendedDecision"] == "APPROVE"
    assert len(data["featureContributions"]) == 6
    assert len(data["stressTestScenarios"]) == 3
    assert data["stressTestScenarios"][2]["stressedPdPct"] >= data["stressTestScenarios"][0]["stressedPdPct"]


def test_predict_pd_high_risk_anomaly():
    res = client.post(
        "/ml/predict-pd",
        json={
            "amount": 900000,
            "tenureMonths": 60,
            "annualIncome": 30000,
            "creditScore": 450,
            "debtToIncomeRatio": 78.0,
            "loanType": "PERSONAL",
        },
    )
    assert res.status_code == 200
    data = res.json()
    assert data["mlProbabilityOfDefault"] > 30.0
    assert data["recommendedDecision"] == "DECLINE"
    assert data["anomaly"]["isAnomaly"] is True


def test_counterfactual_whatif_and_nlp_risk():
    res = client.post(
        "/ml/counterfactual-whatif",
        json={
            "amount": 50000,
            "tenureMonths": 36,
            "annualIncome": 110000,
            "creditScore": 690,
            "debtToIncomeRatio": 32.0,
            "loanType": "BUSINESS",
        },
    )
    assert res.status_code == 200
    body = res.json()
    assert len(body["whatIfScenarios"]) == 3
    assert "gradientBoostingPdPct" in body["modelBreakdown"]

    nlp = client.post(
        "/ml/document-nlp-risk",
        json={"documentText": "Audited GSTIN 27AABCA1234F1Z5 turnover 1850000 with zero late payments."},
    )
    assert nlp.status_code == 200
    nlp_body = nlp.json()
    assert nlp_body["verdict"] == "CLEAR_VERIFIED"
    assert "27AABCA1234F1Z5" in nlp_body["detectedGstins"]
