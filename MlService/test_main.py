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
