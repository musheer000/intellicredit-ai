package com.intellicredit.risk;

import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

@Controller
public class RiskGraphQlController {

    public record RiskSimulationInput(
            double requestedAmount,
            double annualIncome,
            int creditScore,
            int termMonths,
            Integer fraudRiskScore,
            String purpose
    ) {}

    public record MonteCarloRiskResult(
            double probabilityOfDefaultPct,
            double lossGivenDefaultPct,
            double expectedCreditLoss,
            double creditVar99,
            double rarocPercent,
            String capitalVerdict
    ) {}

    private final RiskEventStore eventStore;

    public RiskGraphQlController(RiskEventStore eventStore) {
        this.eventStore = eventStore;
    }

    @QueryMapping
    public RiskEventStore.PortfolioRiskSnapshot portfolioRiskSnapshot() {
        return eventStore.getSnapshot();
    }

    @QueryMapping
    public List<RiskEventStore.RiskEventItem> loanRiskEvents(@Argument String loanId) {
        return eventStore.getEventsForLoan(loanId);
    }

    @QueryMapping
    public MonteCarloRiskResult simulateCreditRisk(@Argument RiskSimulationInput input) {
        double ead = Math.max(1000.0, input.requestedAmount());
        double apr = input.creditScore() >= 740 ? 0.0625 : (input.creditScore() >= 680 ? 0.085 : 0.135);
        double r = apr / 12.0;
        double factor = Math.pow(1 + r, Math.max(6, input.termMonths()));
        double emi = (ead * r * factor) / Math.max(1e-9, factor - 1.0);
        double dti = (emi / Math.max(1.0, input.annualIncome() / 12.0)) * 100.0;
        int fraud = input.fraudRiskScore() != null ? input.fraudRiskScore() : 0;

        double z = -4.2 + (700.0 - input.creditScore()) * 0.014 + Math.max(0.0, dti - 25.0) * 0.045 + (fraud * 0.025);
        double pd = Math.max(0.002, Math.min(0.65, 1.0 / (1.0 + Math.exp(-z))));
        double lgd = (input.purpose() != null && input.purpose().toLowerCase().contains("sme")) ? 0.40 : 0.55;

        int trials = 5000;
        double[] losses = new double[trials];
        Random rng = new Random(42L);
        double rho = 0.20;
        double threshold = -Math.sqrt(2.0) * erfInvApprox(1.0 - 2.0 * pd);

        for (int i = 0; i < trials; i++) {
            double latent = Math.sqrt(rho) * rng.nextGaussian() + Math.sqrt(1.0 - rho) * rng.nextGaussian();
            losses[i] = latent < threshold ? ead * lgd : 0.0;
        }
        Arrays.sort(losses);
        double ecl = pd * lgd * ead;
        double var99 = Math.max(ecl, losses[(int) Math.floor(0.99 * (trials - 1))]);
        double netSpread = ead * Math.max(0.0, apr - 0.038);
        double econCap = Math.max(ead * 0.08, var99 - ecl);
        double raroc = ((netSpread - ecl) / Math.max(1.0, econCap)) * 100.0;
        String verdict = raroc >= 14.0 ? "CAPITAL_EFFICIENT" : (raroc >= 4.0 ? "MARGINAL_SPREAD" : "CAPITAL_DILUTIVE");

        return new MonteCarloRiskResult(
                round2(pd * 100.0),
                round2(lgd * 100.0),
                round2(ecl),
                round2(var99),
                round2(raroc),
                verdict
        );
    }

    private double erfInvApprox(double x) {
        double a = 0.147;
        double ln = Math.log(1.0 - x * x);
        double first = (2.0 / (Math.PI * a)) + (ln / 2.0);
        return Math.signum(x) * Math.sqrt(Math.sqrt(first * first - (ln / a)) - first);
    }

    private double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
