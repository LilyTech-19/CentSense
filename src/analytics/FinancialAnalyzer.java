package analytics;

import model.Account;
import model.ExpenseTransaction;
import model.SavingsGoal;
import model.Transaction;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class FinancialAnalyzer implements FinancialReportable {

    public static final double DEFAULT_NEED_RATIO = 50.0;
    public static final double DEFAULT_WANT_RATIO = 30.0;
    public static final double DEFAULT_SAVINGS_RATIO = 20.0;

    private double targetNeedRatio;
    private double targetWantRatio;
    private double targetSavingsRatio;
    private List<Account> trackedAccounts;

    public FinancialAnalyzer() {
        this(DEFAULT_NEED_RATIO, DEFAULT_WANT_RATIO, DEFAULT_SAVINGS_RATIO);
    }

    public FinancialAnalyzer(double targetNeedRatio, double targetWantRatio, double targetSavingsRatio) {
        this.trackedAccounts = new ArrayList<>();
        assignValidatedRatios(targetNeedRatio, targetWantRatio, targetSavingsRatio);
    }

    public void setTargetRatios(double targetNeedRatio, double targetWantRatio, double targetSavingsRatio) {
        assignValidatedRatios(targetNeedRatio, targetWantRatio, targetSavingsRatio);
    }

    private void assignValidatedRatios(double needRatio, double wantRatio, double savingsRatio) {
        validateRatioComponent(needRatio, "Target NEED ratio");
        validateRatioComponent(wantRatio, "Target WANT ratio");
        validateRatioComponent(savingsRatio, "Target SAVINGS ratio");
        double sum = needRatio + wantRatio + savingsRatio;

        if (Math.abs(sum - 100.0) > 1e-6) throw new IllegalArgumentException(String.format("Target ratios must sum to 100.0%% (received %.2f%%).", sum));

        this.targetNeedRatio = needRatio;
        this.targetWantRatio = wantRatio;
        this.targetSavingsRatio = savingsRatio;
    }

    private static void validateRatioComponent(double value, String label) {
        if (!Double.isFinite(value) || value < 0.0) throw new IllegalArgumentException(label + " must be a finite value greater than or equal to zero.");
    }

    public Map<String, Double> calculateNeedWantRatio(Account a) {
        if (a == null) throw new IllegalArgumentException("Account cannot be null.");
        return computeRatioInternal(Collections.singletonList(a));
    }

    public Map<String, Double> calculateNeedWantRatio(List<Account> list) {
        validateAccountList(list);
        this.trackedAccounts = new ArrayList<>(list);
        return computeRatioInternal(list);
    }

    private Map<String, Double> computeRatioInternal(List<Account> list) {
        Map<String, Double> totals = calculateExpenseTotalsInternal(list);
        BigDecimal need = BigDecimal.valueOf(totals.get(ExpenseTransaction.PRIORITY_NEED));
        BigDecimal want = BigDecimal.valueOf(totals.get(ExpenseTransaction.PRIORITY_WANT));
        BigDecimal savings = BigDecimal.valueOf(totals.get(ExpenseTransaction.PRIORITY_SAVINGS));
        BigDecimal grandTotal = need.add(want).add(savings);

        Map<String, Double> percentages = new LinkedHashMap<>();
        if (grandTotal.compareTo(BigDecimal.ZERO) <= 0) {
            percentages.put(ExpenseTransaction.PRIORITY_NEED, 0.0);
            percentages.put(ExpenseTransaction.PRIORITY_WANT, 0.0);
            percentages.put(ExpenseTransaction.PRIORITY_SAVINGS, 0.0);
            return percentages;
        }

        double totalDouble = grandTotal.doubleValue();
        percentages.put(ExpenseTransaction.PRIORITY_NEED, (need.doubleValue() / totalDouble) * 100.0);
        percentages.put(ExpenseTransaction.PRIORITY_WANT, (want.doubleValue() / totalDouble) * 100.0);
        percentages.put(ExpenseTransaction.PRIORITY_SAVINGS, (savings.doubleValue() / totalDouble) * 100.0);
        return percentages;
    }

    public Map<String, Double> calculateExpenseTotalsByPriority(List<Account> list) {
        validateAccountList(list);
        return calculateExpenseTotalsInternal(list);
    }

    private Map<String, Double> calculateExpenseTotalsInternal(List<Account> list) {
        BigDecimal needTotal = BigDecimal.ZERO;
        BigDecimal wantTotal = BigDecimal.ZERO;
        BigDecimal savingsTotal = BigDecimal.ZERO;

        for (Account account : list) {
            for (Transaction tx : account.getTransactions()) {
                if (tx instanceof ExpenseTransaction expense) {
                    BigDecimal amt = BigDecimal.valueOf(expense.getAmount());
                    switch (expense.getPriorityTag()) {
                        case ExpenseTransaction.PRIORITY_NEED -> needTotal = needTotal.add(amt);
                        case ExpenseTransaction.PRIORITY_WANT -> wantTotal = wantTotal.add(amt);
                        case ExpenseTransaction.PRIORITY_SAVINGS -> savingsTotal = savingsTotal.add(amt);
                        default -> { }
                    }
                }
            }
        }

        Map<String, Double> totals = new LinkedHashMap<>();
        totals.put(ExpenseTransaction.PRIORITY_NEED, needTotal.doubleValue());
        totals.put(ExpenseTransaction.PRIORITY_WANT, wantTotal.doubleValue());
        totals.put(ExpenseTransaction.PRIORITY_SAVINGS, savingsTotal.doubleValue());
        return totals;
    }

    public boolean isWantSpendingOverTarget(Map<String, Double> ratio) {
        if (ratio == null) throw new IllegalArgumentException("Ratio map cannot be null.");
        return ratio.getOrDefault(ExpenseTransaction.PRIORITY_WANT, 0.0) > targetWantRatio;
    }

    public double calculateDailyBurnRate(Account a) {
        if (a == null) throw new IllegalArgumentException("Account cannot be null.");

        BigDecimal totalConsumption = BigDecimal.ZERO;
        LocalDate earliestDate = null;
        LocalDate latestDate = null;

        for (Transaction tx : a.getTransactions()) {
            if (tx instanceof ExpenseTransaction expense
                    && !ExpenseTransaction.PRIORITY_SAVINGS.equals(expense.getPriorityTag())) {
                totalConsumption = totalConsumption.add(BigDecimal.valueOf(expense.getAmount()));
                LocalDate txDate = expense.getDate();

                if (earliestDate == null || txDate.isBefore(earliestDate)) earliestDate = txDate;
                if (latestDate == null || txDate.isAfter(latestDate)) latestDate = txDate;
            }
        }

        if (earliestDate == null || totalConsumption.compareTo(BigDecimal.ZERO) <= 0) return 0.0;

        LocalDate today = LocalDate.now();
        LocalDate effectiveEnd = latestDate.isAfter(today) ? latestDate : today;
        long spanDays = Math.max(1L, ChronoUnit.DAYS.between(earliestDate, effectiveEnd) + 1L);
        return totalConsumption.doubleValue() / spanDays;
    }

    public int calculateRunwayDays(Account a) {
        if (a == null) throw new IllegalArgumentException("Account cannot be null.");

        if (a.getBalance() <= 0.0) return 0;
        double dailyBurn = calculateDailyBurnRate(a);
        return calculateRunwayDays(a.getBalance(), dailyBurn, 1);
    }

    public int calculateRunwayDays(double balance, double spendingRate, int periodUnit) {
        if (!Double.isFinite(balance)) throw new IllegalArgumentException("Balance must be a finite number.");
        if (!Double.isFinite(spendingRate) || spendingRate < 0.0) throw new IllegalArgumentException("Spending rate must be a finite value greater than or equal to zero.");
        if (periodUnit != 1 && periodUnit != 7) throw new IllegalArgumentException("Period unit must be 1 (daily) or 7 (weekly).");
        if (balance <= 0.0) return 0;

        double dailyBurn = spendingRate / periodUnit;
        if (dailyBurn <= 0.0) return Integer.MAX_VALUE;

        double rawDays = Math.floor(balance / dailyBurn);
        if (!Double.isFinite(rawDays) || rawDays >= Integer.MAX_VALUE) return Integer.MAX_VALUE;

        return (int) rawDays;
    }

    public String getRunwayWarningTier(int runwayDays) {
        if (runwayDays == Integer.MAX_VALUE) return "INDEFINITE";
        if (runwayDays > 7) return "SAFE";
        if (runwayDays >= 3) return "LOW_RUNWAY";
        return "CRITICAL";
    }

    public String formatRunwaySummary(int runwayDays) {
        if (runwayDays <= 0) return "0 days (Balance depleted) [CRITICAL]";
        if (runwayDays == Integer.MAX_VALUE) return "Indefinite (No active spending recorded) [SAFE]";

        int weeks = runwayDays / 7;
        int extraDays = runwayDays % 7;
        LocalDate today = LocalDate.now();
        long maxDays = ChronoUnit.DAYS.between(today, LocalDate.MAX);
        String depletionText = (runwayDays <= maxDays)
                ? today.plusDays(runwayDays).toString()
                : "Beyond LocalDate.MAX";
        return String.format(
                "%d day(s) (%d wk(s) %d day(s)) | Depletes: %s [%s]",
                runwayDays,
                weeks,
                extraDays,
                depletionText,
                getRunwayWarningTier(runwayDays));
    }

    public int calculateNoSpendStreak(List<Account> list) {
        validateAccountList(list);
        this.trackedAccounts = new ArrayList<>(list);

        Set<LocalDate> wantDates = new HashSet<>();
        LocalDate earliestDate = null;

        for (Account account : list) {
            for (Transaction tx : account.getTransactions()) {
                LocalDate txDate = tx.getDate();
                if (earliestDate == null || txDate.isBefore(earliestDate)) {
                    earliestDate = txDate;
                }
                if (tx instanceof ExpenseTransaction expense
                        && ExpenseTransaction.PRIORITY_WANT.equals(expense.getPriorityTag())) {
                    wantDates.add(txDate);
                }
            }
        }

        LocalDate today = LocalDate.now();
        if (earliestDate == null || earliestDate.isAfter(today)) {
            return 0;
        }

        int streak = 0;
        LocalDate cursor = today;
        while (!cursor.isBefore(earliestDate) && !wantDates.contains(cursor)) {
            streak++;
            cursor = cursor.minusDays(1);
        }
        return streak;
    }

    public int computeHealthScore(List<Account> list) {
        validateAccountList(list);
        this.trackedAccounts = new ArrayList<>(list);
        if (list.isEmpty()) {
            return 0;
        }

        Map<String, Double> totals = calculateExpenseTotalsInternal(list);
        double totalExpenses = totals.get(ExpenseTransaction.PRIORITY_NEED)
                + totals.get(ExpenseTransaction.PRIORITY_WANT)
                + totals.get(ExpenseTransaction.PRIORITY_SAVINGS);
        double ratioScore;
        if (totalExpenses <= 0.0) {
            ratioScore = 15.0;
        } else {
            Map<String, Double> ratio = computeRatioInternal(list);
            double needPct = ratio.get(ExpenseTransaction.PRIORITY_NEED);
            double wantPct = ratio.get(ExpenseTransaction.PRIORITY_WANT);
            double savingsPct = ratio.get(ExpenseTransaction.PRIORITY_SAVINGS);

            double penalty = Math.max(0.0, wantPct - targetWantRatio) * 0.6
                    + Math.max(0.0, targetSavingsRatio - savingsPct) * 0.4
                    + Math.max(0.0, needPct - targetNeedRatio) * 0.3;
            ratioScore = clamp(30.0 - penalty, 0.0, 30.0);
        }

        double runwaySum = 0.0;
        double safetyAndGoalSum = 0.0;
        for (Account account : list) {
            int runwayDays = calculateRunwayDays(account);
            double acctRunwayScore;
            if (account.getBalance() <= 0.0) {
                acctRunwayScore = 0.0;
            } else if (runwayDays >= 14) {
                acctRunwayScore = 30.0;
            } else if (runwayDays >= 8) {
                acctRunwayScore = 20.0 + ((runwayDays - 7) * 10.0) / 7.0;
            } else if (runwayDays >= 3) {
                acctRunwayScore = 10.0 + ((runwayDays - 3) * 10.0) / 4.0;
            } else {
                acctRunwayScore = runwayDays * 3.0;
            }
            runwaySum += acctRunwayScore;

            SavingsGoal goal = account.getSavingsGoal();
            double goalComponent = (goal == null)
                    ? 0.0
                    : (goal.getCompletionPercentage() / 100.0) * 12.5;
            double buffer = account.getEmergencyBuffer();
            double bufferComponent;
            if (buffer <= 0.0) {
                bufferComponent = (account.getBalance() > 0.0) ? 12.5 : 0.0;
            } else {
                bufferComponent = Math.min(1.0, account.getBalance() / buffer) * 12.5;
            }
            safetyAndGoalSum += (goalComponent + bufferComponent);
        }

        double runwayScore = runwaySum / list.size();
        double safetyAndGoalScore = safetyAndGoalSum / list.size();

        double streakScore = Math.min(15.0, calculateNoSpendStreak(list) * 2.5);

        int rounded = (int) Math.round(ratioScore + runwayScore + safetyAndGoalScore + streakScore);
        if (rounded < 0) {
            return 0;
        }
        return Math.min(rounded, 100);
    }

    public String getHealthRating(int score) {
        if (score >= 75) {
            return "Healthy";
        }
        if (score >= 45) {
            return "Moderate";
        }
        return "At Risk";
    }

    @Override
    public String generateReport() {
        StringBuilder sb = new StringBuilder();
        sb.append("============================================================\n");
        sb.append(" CENTSENSE FINANCIAL ANALYTICS REPORT\n");
        sb.append("============================================================\n");
        if (trackedAccounts.isEmpty()) {
            sb.append(" No accounts available to analyze.\n");
            sb.append("============================================================");
            return sb.toString();
        }

        int score = computeHealthScore(trackedAccounts);
        Map<String, Double> ratio = computeRatioInternal(trackedAccounts);
        Map<String, Double> totals = calculateExpenseTotalsInternal(trackedAccounts);
        int streak = calculateNoSpendStreak(trackedAccounts);

        sb.append(String.format(" Overall Health Score : %d / 100 (%s)%n", score, getHealthRating(score)));
        sb.append(String.format(" No-Spend WANT Streak : %d day(s)%n", streak));
        sb.append(String.format(
                " Target Ratio (N/W/S) : %.1f%% / %.1f%% / %.1f%%%n",
                targetNeedRatio, targetWantRatio, targetSavingsRatio));
        sb.append(String.format(
                " Actual Ratio (N/W/S) : %.1f%% / %.1f%% / %.1f%%%n",
                ratio.get(ExpenseTransaction.PRIORITY_NEED),
                ratio.get(ExpenseTransaction.PRIORITY_WANT),
                ratio.get(ExpenseTransaction.PRIORITY_SAVINGS)));
        sb.append(String.format(
                " Totals (N / W / S)   : PHP %,.2f / PHP %,.2f / PHP %,.2f%n",
                totals.get(ExpenseTransaction.PRIORITY_NEED),
                totals.get(ExpenseTransaction.PRIORITY_WANT),
                totals.get(ExpenseTransaction.PRIORITY_SAVINGS)));
        if (isWantSpendingOverTarget(ratio)) {
            sb.append(String.format(
                    " [ALERT] WANT spending (%.1f%%) exceeds target (%.1f%%)!%n",
                    ratio.get(ExpenseTransaction.PRIORITY_WANT),
                    targetWantRatio));
        }
        sb.append("------------------------------------------------------------\n");
        for (Account account : trackedAccounts) {
            int runway = calculateRunwayDays(account);
            String bufferText = account.isEmergencyBufferMet()
                    ? "READY"
                    : String.format("Shortfall PHP %,.2f", account.getEmergencyBufferGap());
            sb.append(String.format(" Wallet : %s (%s)%n", account.getAccountName(), account.getAccountId()));
            sb.append(String.format("   Balance : PHP %,.2f | Buffer: %s%n", account.getBalance(), bufferText));
            sb.append(String.format("   Runway  : %s%n", formatRunwaySummary(runway)));
            SavingsGoal goal = account.getSavingsGoal();
            if (goal != null) {
                sb.append(String.format(
                        "   Goal    : %s (%.1f%% | Remaining PHP %,.2f)%n",
                        goal.getGoalName(),
                        goal.getCompletionPercentage(),
                        goal.getRemainingAmount()));
            }
        }
        sb.append("============================================================");
        return sb.toString();
    }

    public double getTargetNeedRatio() {
        return targetNeedRatio;
    }

    public double getTargetWantRatio() {
        return targetWantRatio;
    }

    public double getTargetSavingsRatio() {
        return targetSavingsRatio;
    }

    public List<Account> getTrackedAccounts() {
        return Collections.unmodifiableList(trackedAccounts);
    }

    public void setTrackedAccounts(List<Account> accounts) {
        validateAccountList(accounts);
        this.trackedAccounts = new ArrayList<>(accounts);
    }

    private static void validateAccountList(List<Account> list) {
        if (list == null) {
            throw new IllegalArgumentException("Account list cannot be null.");
        }
        for (Account account : list) {
            if (account == null) {
                throw new IllegalArgumentException("Account list cannot contain null entries.");
            }
        }
    }

    private static double clamp(double value, double min, double max) {
        if (value < min) {
            return min;
        }
        return (value > max) ? max : value;
    }
}
