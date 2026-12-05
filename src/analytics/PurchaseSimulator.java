package analytics;

import model.Account;
import model.ExpenseTransaction;
import model.SavingsGoal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class PurchaseSimulator implements FinancialReportable {

    private FinancialAnalyzer analyzer;
    private String lastReport;

    public PurchaseSimulator(FinancialAnalyzer analyzer) {
        if (analyzer == null) {
            throw new IllegalArgumentException("FinancialAnalyzer cannot be null.");
        }
        this.analyzer = analyzer;
    }

    public String evaluateAffordability(Account a, double cost, String priority) {
        validateInputs(a, cost, priority);
        String normalizedPriority = normalizePriority(priority);
        double currentBalance = a.getBalance();

        if (cost > currentBalance) {
            double shortfall = BigDecimal.valueOf(cost)
                    .subtract(BigDecimal.valueOf(currentBalance))
                    .doubleValue();
            String verdict = String.format(
                    "Not Recommended - Insufficient funds in '%s' (short by PHP %,.2f).",
                    a.getAccountName(),
                    shortfall);
            this.lastReport = verdict;
            return verdict;
        }

        Account simulated = a.deepCopy();
        simulated.addTransaction(new ExpenseTransaction(
                cost,
                LocalDate.now(),
                "Affordability Check",
                "Simulation",
                normalizedPriority));

        double newBalance = simulated.getBalance();
        boolean breachesBuffer = !simulated.isEmergencyBufferMet();
        int newRunway = analyzer.calculateRunwayDays(simulated);
        String newTier = analyzer.getRunwayWarningTier(newRunway);
        Map<String, Double> newRatio = analyzer.calculateNeedWantRatio(simulated);
        double newWantPct = newRatio.get(ExpenseTransaction.PRIORITY_WANT);

        List<String> reasons = new ArrayList<>();

        if (ExpenseTransaction.PRIORITY_WANT.equals(normalizedPriority)
                && (breachesBuffer || newBalance == 0.0 || "CRITICAL".equals(newTier))) {
            if (newBalance == 0.0) {
                reasons.add("depletes your entire wallet balance");
            }
            if (breachesBuffer) {
                reasons.add(String.format(
                        "breaches your emergency buffer (shortfall of PHP %,.2f)",
                        simulated.getEmergencyBufferGap()));
            }
            if ("CRITICAL".equals(newTier)) {
                reasons.add(String.format("drops runway to CRITICAL (%d day(s))", newRunway));
            }
            String verdict = "Not Recommended - Discretionary WANT purchase " + String.join("; ", reasons) + ".";
            this.lastReport = verdict;
            return verdict;
        }

        if (breachesBuffer) {
            reasons.add(String.format(
                    "leaves balance below emergency buffer (PHP %,.2f shortfall)",
                    simulated.getEmergencyBufferGap()));
        }
        if ("CRITICAL".equals(newTier) || "LOW_RUNWAY".equals(newTier)) {
            reasons.add(String.format("reduces wallet runway to %s (%d day(s))", newTier, newRunway));
        }
        if (ExpenseTransaction.PRIORITY_WANT.equals(normalizedPriority)
                && newWantPct > analyzer.getTargetWantRatio()) {
            reasons.add(String.format(
                    "pushes WANT ratio to %.1f%% (above %.1f%% target)",
                    newWantPct,
                    analyzer.getTargetWantRatio()));
        }
        SavingsGoal goal = a.getSavingsGoal();
        if (goal != null && goal.getRemainingAmount() > 0.0 && cost > currentBalance * 0.30) {
            reasons.add(String.format(
                    "consumes %.1f%% of available funds while '%s' still needs PHP %,.2f",
                    (cost / currentBalance) * 100.0,
                    goal.getGoalName(),
                    goal.getRemainingAmount()));
        }

        String verdict;
        if (!reasons.isEmpty()) {
            verdict = "Proceed with Caution - Purchase is affordable, but " + String.join("; ", reasons) + ".";
        } else {
            verdict = String.format(
                    "Safe to Buy - Within budget, emergency buffer stays intact, and runway remains %s.",
                    formatRunwayShort(newRunway));
        }
        this.lastReport = verdict;
        return verdict;
    }

    public String simulateImpact(Account a, double cost, String priority) {
        validateInputs(a, cost, priority);
        String normalizedPriority = normalizePriority(priority);

        double beforeBalance = a.getBalance();
        int beforeRunway = analyzer.calculateRunwayDays(a);
        Map<String, Double> beforeRatio = analyzer.calculateNeedWantRatio(a);
        String beforeBufferText = a.isEmergencyBufferMet()
                ? "READY"
                : String.format("Shortfall PHP %,.2f", a.getEmergencyBufferGap());

        String verdict = evaluateAffordability(a, cost, normalizedPriority);

        StringBuilder sb = new StringBuilder();
        sb.append("============================================================\n");
        sb.append(" PURCHASE IMPACT SIMULATION (NON-DESTRUCTIVE)\n");
        sb.append("============================================================\n");
        sb.append(String.format(" Account          : %s (%s)%n", a.getAccountName(), a.getAccountId()));
        sb.append(String.format(" Planned Purchase : PHP %,.2f [%s]%n", cost, normalizedPriority));
        sb.append("------------------------------------------------------------\n");

        if (cost > beforeBalance) {
            double shortfall = BigDecimal.valueOf(cost)
                    .subtract(BigDecimal.valueOf(beforeBalance))
                    .doubleValue();
            sb.append(String.format(" Before Balance   : PHP %,.2f%n", beforeBalance));
            sb.append(String.format(" After Balance    : INSUFFICIENT FUNDS (Short by PHP %,.2f)%n", shortfall));
            sb.append(String.format(" Before Runway    : %s%n", analyzer.formatRunwaySummary(beforeRunway)));
            sb.append(String.format(" Emergency Buffer : %s%n", beforeBufferText));
            sb.append("------------------------------------------------------------\n");
            sb.append(" Verdict: ").append(verdict).append("\n");
            sb.append("============================================================");
            this.lastReport = sb.toString();
            return this.lastReport;
        }

        Account simulated = a.deepCopy();
        simulated.addTransaction(new ExpenseTransaction(
                cost,
                LocalDate.now(),
                "Simulated Purchase",
                "Simulation",
                normalizedPriority));

        double afterBalance = simulated.getBalance();
        int afterRunway = analyzer.calculateRunwayDays(simulated);
        Map<String, Double> afterRatio = analyzer.calculateNeedWantRatio(simulated);
        String afterBufferText = simulated.isEmergencyBufferMet()
                ? "READY"
                : String.format("Shortfall PHP %,.2f", simulated.getEmergencyBufferGap());

        String runwayDropText = formatRunwayDelta(beforeRunway, afterRunway);
        String goalDelayText = estimateGoalDelayText(a.getSavingsGoal(), cost);

        sb.append(String.format(" %-18s | %-18s | %-18s%n", "Metric", "Before", "After"));
        sb.append("--------------------+--------------------+------------------\n");
        sb.append(String.format(
                " %-18s | PHP %-14s | PHP %-14s%n",
                "Balance",
                String.format("%,.2f", beforeBalance),
                String.format("%,.2f", afterBalance)));
        sb.append(String.format(
                " %-18s | %-18s | %-18s%n",
                "Emergency Buffer",
                beforeBufferText,
                afterBufferText));
        sb.append(String.format(
                " %-18s | %-18s | %-18s%n",
                "Runway",
                formatRunwayShort(beforeRunway),
                formatRunwayShort(afterRunway)));
        sb.append(String.format(
                " %-18s | %-18s | %-18s%n",
                "NEED / WANT / SAV",
                formatRatioCompact(beforeRatio),
                formatRatioCompact(afterRatio)));
        sb.append("------------------------------------------------------------\n");
        sb.append(String.format(" Runway Change    : %s%n", runwayDropText));
        sb.append(String.format(" Goal Pace Impact : %s%n", goalDelayText));
        sb.append(String.format(" Verdict          : %s%n", verdict));
        sb.append("============================================================");

        this.lastReport = sb.toString();
        return this.lastReport;
    }

    @Override
    public String generateReport() {
        if (lastReport == null || lastReport.isEmpty()) {
            return "============================================================\n"
                    + " PURCHASE SIMULATOR REPORT\n"
                    + "------------------------------------------------------------\n"
                    + " No purchase simulations have been run in this session.\n"
                    + "============================================================";
        }
        return lastReport;
    }

    public FinancialAnalyzer getAnalyzer() {
        return analyzer;
    }

    private static void validateInputs(Account a, double cost, String priority) {
        if (a == null) {
            throw new IllegalArgumentException("Account cannot be null.");
        }
        if (!Double.isFinite(cost) || cost <= 0.0) {
            throw new IllegalArgumentException("Purchase cost must be a finite value greater than zero.");
        }
        normalizePriority(priority);
    }

    private static String normalizePriority(String priority) {
        if (priority == null || priority.trim().isEmpty()) {
            throw new IllegalArgumentException("Priority tag cannot be null or blank.");
        }
        String normalized = priority.trim().toUpperCase(Locale.ROOT);
        if (!ExpenseTransaction.PRIORITY_NEED.equals(normalized)
                && !ExpenseTransaction.PRIORITY_WANT.equals(normalized)
                && !ExpenseTransaction.PRIORITY_SAVINGS.equals(normalized)) {
            throw new IllegalArgumentException(
                    "Invalid priority tag: '" + priority + "'. Allowed values are NEED, WANT, or SAVINGS.");
        }
        return normalized;
    }

    private String formatRunwayShort(int runwayDays) {
        if (runwayDays <= 0) {
            return "0d (Depleted)";
        }
        if (runwayDays == Integer.MAX_VALUE) {
            return "Indefinite";
        }
        return runwayDays + "d [" + analyzer.getRunwayWarningTier(runwayDays) + "]";
    }

    private static String formatRunwayDelta(int beforeDays, int afterDays) {
        if (beforeDays == Integer.MAX_VALUE && afterDays == Integer.MAX_VALUE) {
            return "Remains indefinite";
        }
        if (beforeDays == Integer.MAX_VALUE) {
            return "Drops from indefinite to " + afterDays + " day(s)";
        }
        int drop = Math.max(0, beforeDays - afterDays);
        return String.format("-%d day(s) (%d -> %d)", drop, beforeDays, afterDays);
    }

    private static String formatRatioCompact(Map<String, Double> ratio) {
        return String.format(
                "%.0f%%/%.0f%%/%.0f%%",
                ratio.get(ExpenseTransaction.PRIORITY_NEED),
                ratio.get(ExpenseTransaction.PRIORITY_WANT),
                ratio.get(ExpenseTransaction.PRIORITY_SAVINGS));
    }

    private static String estimateGoalDelayText(SavingsGoal goal, double cost) {
        if (goal == null) {
            return "No savings goal configured";
        }
        if (goal.getRemainingAmount() <= 0.0) {
            return String.format("Goal '%s' already 100%% funded", goal.getGoalName());
        }
        if (goal.getCurrentSaved() <= 0.0) {
            return String.format("Goal '%s' has no saving pace yet (PHP %,.2f remaining)",
                    goal.getGoalName(), goal.getRemainingAmount());
        }
        long elapsedDays = Math.max(1L, ChronoUnit.DAYS.between(goal.getStartDate(), LocalDate.now()));
        double dailyPace = goal.getCurrentSaved() / elapsedDays;
        long equivalentDays = (long) Math.ceil(cost / dailyPace);
        return String.format(
                "Equals ~%d day(s) of saving pace toward '%s'",
                equivalentDays,
                goal.getGoalName());
    }
}
