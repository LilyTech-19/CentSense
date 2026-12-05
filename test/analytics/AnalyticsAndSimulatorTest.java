package analytics;

import model.Account;
import model.ExpenseTransaction;
import model.IncomeTransaction;
import model.SavingsGoal;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public class AnalyticsAndSimulatorTest {

    private static final double EPSILON = 1e-6;

    private static int passedCount = 0;
    private static int failedCount = 0;

    public static void main(String[] args) {
        System.out.println("============================================================");
        System.out.println(" CentSense Analytics & Purchase Simulator Test Suite");
        System.out.println("============================================================");

        runTest("FinancialAnalyzer target ratio validation & defaults", AnalyticsAndSimulatorTest::testTargetRatios);
        runTest("FinancialAnalyzer overloaded calculateNeedWantRatio", AnalyticsAndSimulatorTest::testNeedWantRatios);
        runTest("FinancialAnalyzer runway countdown (auto & manual)", AnalyticsAndSimulatorTest::testRunwayCountdown);
        runTest("FinancialAnalyzer no-spend WANT streak calculation", AnalyticsAndSimulatorTest::testNoSpendStreak);
        runTest("FinancialAnalyzer health score bounds & rating tiers", AnalyticsAndSimulatorTest::testHealthScore);
        runTest("PurchaseSimulator affordability classification tiers", AnalyticsAndSimulatorTest::testAffordabilityTiers);
        runTest("PurchaseSimulator non-destructive simulation isolation", AnalyticsAndSimulatorTest::testNonDestructiveSimulation);
        runTest("Polymorphic FinancialReportable report generation", AnalyticsAndSimulatorTest::testPolymorphicReporting);

        System.out.println("============================================================");
        System.out.printf(" Summary: %d passed, %d failed%n", passedCount, failedCount);
        System.out.println("============================================================");

        if (failedCount > 0) {
            System.exit(1);
        }
    }

    private static void runTest(String name, Runnable testBody) {
        try {
            testBody.run();
            passedCount++;
            System.out.println("[PASS] " + name);
        } catch (Throwable ex) {
            failedCount++;
            System.out.println("[FAIL] " + name + " -> " + ex.getClass().getSimpleName() + ": " + ex.getMessage());
            ex.printStackTrace(System.out);
        }
    }

    private static void testTargetRatios() {
        FinancialAnalyzer defaults = new FinancialAnalyzer();
        assertClose(50.0, defaults.getTargetNeedRatio(), "Default NEED target");
        assertClose(30.0, defaults.getTargetWantRatio(), "Default WANT target");
        assertClose(20.0, defaults.getTargetSavingsRatio(), "Default SAVINGS target");

        FinancialAnalyzer custom = new FinancialAnalyzer(60.0, 20.0, 20.0);
        assertClose(60.0, custom.getTargetNeedRatio(), "Custom NEED target");
        assertClose(20.0, custom.getTargetWantRatio(), "Custom WANT target");
        assertClose(20.0, custom.getTargetSavingsRatio(), "Custom SAVINGS target");

        assertThrows(IllegalArgumentException.class, () -> new FinancialAnalyzer(50.0, 30.0, 10.0));
        assertThrows(IllegalArgumentException.class, () -> new FinancialAnalyzer(-10.0, 60.0, 50.0));
        assertThrows(IllegalArgumentException.class, () -> defaults.setTargetRatios(Double.NaN, 50.0, 50.0));
        assertThrows(IllegalArgumentException.class, () -> defaults.setTargetRatios(50.0, 50.0, 10.0));
    }

    private static void testNeedWantRatios() {
        LocalDate today = LocalDate.now();
        FinancialAnalyzer analyzer = new FinancialAnalyzer(50.0, 30.0, 20.0);

        assertThrows(IllegalArgumentException.class, () -> analyzer.calculateNeedWantRatio((Account) null));
        assertThrows(IllegalArgumentException.class, () -> analyzer.calculateNeedWantRatio((List<Account>) null));
        assertThrows(IllegalArgumentException.class,
                () -> analyzer.calculateNeedWantRatio(Collections.singletonList((Account) null)));

        Account cash = new Account("Cash", 2000.0, 500.0,
                new SavingsGoal("G1", 1000.0, today, today.plusDays(30)));
        Account digital = new Account("Digital", 2000.0, 500.0,
                new SavingsGoal("G2", 1000.0, today, today.plusDays(30)));

        Map<String, Double> emptyRatio = analyzer.calculateNeedWantRatio(cash);
        assertClose(0.0, emptyRatio.get(ExpenseTransaction.PRIORITY_NEED), "Empty NEED should be 0");
        assertClose(0.0, emptyRatio.get(ExpenseTransaction.PRIORITY_WANT), "Empty WANT should be 0");
        assertClose(0.0, emptyRatio.get(ExpenseTransaction.PRIORITY_SAVINGS), "Empty SAVINGS should be 0");

        cash.addTransaction(new ExpenseTransaction(500.0, today, "Groceries", "Food", "NEED"));
        cash.addTransaction(new ExpenseTransaction(300.0, today, "Shoes", "Shopping", "WANT"));
        cash.depositToGoal(200.0);

        Map<String, Double> singleRatio = analyzer.calculateNeedWantRatio(cash);
        assertClose(50.0, singleRatio.get(ExpenseTransaction.PRIORITY_NEED), "Single NEED ratio");
        assertClose(30.0, singleRatio.get(ExpenseTransaction.PRIORITY_WANT), "Single WANT ratio");
        assertClose(20.0, singleRatio.get(ExpenseTransaction.PRIORITY_SAVINGS), "Single SAVINGS ratio");
        assertTrue(!analyzer.isWantSpendingOverTarget(singleRatio), "30% WANT equals 30% target, not over");

        digital.addTransaction(new ExpenseTransaction(1000.0, today, "Concert", "Leisure", "WANT"));
        Map<String, Double> multiRatio = analyzer.calculateNeedWantRatio(Arrays.asList(cash, digital));
        assertClose(25.0, multiRatio.get(ExpenseTransaction.PRIORITY_NEED), "Combined NEED ratio");
        assertClose(65.0, multiRatio.get(ExpenseTransaction.PRIORITY_WANT), "Combined WANT ratio");
        assertClose(10.0, multiRatio.get(ExpenseTransaction.PRIORITY_SAVINGS), "Combined SAVINGS ratio");
        assertTrue(analyzer.isWantSpendingOverTarget(multiRatio), "65% WANT must trigger over-target alert");
    }

    private static void testRunwayCountdown() {
        LocalDate today = LocalDate.now();
        FinancialAnalyzer analyzer = new FinancialAnalyzer();

        assertThrows(IllegalArgumentException.class, () -> analyzer.calculateRunwayDays(null));
        assertThrows(IllegalArgumentException.class, () -> analyzer.calculateRunwayDays(1000.0, -5.0, 1));
        assertThrows(IllegalArgumentException.class, () -> analyzer.calculateRunwayDays(1000.0, 100.0, 30));
        assertThrows(IllegalArgumentException.class, () -> analyzer.calculateRunwayDays(Double.NaN, 100.0, 1));

        assertEquals(0, analyzer.calculateRunwayDays(0.0, 100.0, 1), "Depleted balance -> 0 days");
        assertEquals(Integer.MAX_VALUE, analyzer.calculateRunwayDays(1000.0, 0.0, 1), "Zero burn -> indefinite");
        assertEquals(10, analyzer.calculateRunwayDays(1000.0, 100.0, 1), "1000 / 100 daily = 10 days");
        assertEquals(14, analyzer.calculateRunwayDays(1400.0, 700.0, 7), "1400 / (700/7) weekly = 14 days");

        assertEquals("CRITICAL", analyzer.getRunwayWarningTier(0), "0d -> CRITICAL");
        assertEquals("CRITICAL", analyzer.getRunwayWarningTier(2), "2d -> CRITICAL");
        assertEquals("LOW_RUNWAY", analyzer.getRunwayWarningTier(3), "3d -> LOW_RUNWAY");
        assertEquals("LOW_RUNWAY", analyzer.getRunwayWarningTier(7), "7d -> LOW_RUNWAY");
        assertEquals("SAFE", analyzer.getRunwayWarningTier(8), "8d -> SAFE");
        assertEquals("INDEFINITE", analyzer.getRunwayWarningTier(Integer.MAX_VALUE), "MAX -> INDEFINITE");

        Account savingsOnly = new Account("Savings Only", 1000.0, 500.0,
                new SavingsGoal("G", 2000.0, today, today.plusDays(30)));
        savingsOnly.depositToGoal(200.0);
        assertClose(0.0, analyzer.calculateDailyBurnRate(savingsOnly), "SAVINGS transfer must not count as burn");
        assertEquals(Integer.MAX_VALUE, analyzer.calculateRunwayDays(savingsOnly), "Savings-only account has indefinite runway");

        Account active = new Account("Active", 1500.0, 300.0,
                new SavingsGoal("G2", 2000.0, today.minusDays(9), today.plusDays(30)));
        active.addTransaction(new ExpenseTransaction(1000.0, today.minusDays(9), "Bills", "Utilities", "NEED"));
        assertClose(100.0, analyzer.calculateDailyBurnRate(active), "1000 over 10 days = 100/day");
        assertEquals(5, analyzer.calculateRunwayDays(active), "500 remaining at 100/day = 5 days");
        assertTrue(analyzer.formatRunwaySummary(5).contains("LOW_RUNWAY"), "5d summary should show LOW_RUNWAY");
        assertTrue(analyzer.formatRunwaySummary(0).contains("Balance depleted"), "0d summary text");
        assertTrue(analyzer.formatRunwaySummary(Integer.MAX_VALUE).contains("Indefinite"), "Indefinite summary text");
    }

    private static void testNoSpendStreak() {
        LocalDate today = LocalDate.now();
        FinancialAnalyzer analyzer = new FinancialAnalyzer();

        assertThrows(IllegalArgumentException.class, () -> analyzer.calculateNoSpendStreak(null));

        Account account = new Account("Wallet", 1000.0, 200.0,
                new SavingsGoal("G", 1000.0, today.minusDays(10), today.plusDays(20)));
        assertEquals(0, analyzer.calculateNoSpendStreak(Collections.singletonList(account)),
                "Account with zero transactions has 0 streak");

        account.addTransaction(new IncomeTransaction(2000.0, today.minusDays(6), "Allowance", "Home"));
        account.addTransaction(new ExpenseTransaction(100.0, today.minusDays(4), "Rice", "Food", "NEED"));
        account.addTransaction(new ExpenseTransaction(150.0, today.minusDays(3), "Milk Tea", "Drinks", "WANT"));
        assertEquals(3, analyzer.calculateNoSpendStreak(Collections.singletonList(account)),
                "WANT 3 days ago should yield 3 WANT-free days (today, -1, -2)");

        account.addTransaction(new ExpenseTransaction(50.0, today, "Candy", "Snacks", "WANT"));
        assertEquals(0, analyzer.calculateNoSpendStreak(Collections.singletonList(account)),
                "WANT expense today must reset streak to 0");
    }

    private static void testHealthScore() {
        LocalDate today = LocalDate.now();
        FinancialAnalyzer analyzer = new FinancialAnalyzer();

        assertEquals(0, analyzer.computeHealthScore(Collections.emptyList()), "Empty list score should be 0");

        SavingsGoal healthyGoal = new SavingsGoal("Laptop", 1000.0, 900.0, today.minusDays(20), today.plusDays(10));
        Account healthy = new Account("Healthy", 5000.0, 1000.0, healthyGoal);
        healthy.addTransaction(new ExpenseTransaction(500.0, today.minusDays(10), "Food", "Food", "NEED"));
        healthy.addTransaction(new ExpenseTransaction(300.0, today.minusDays(6), "Book", "Leisure", "WANT"));
        healthy.addTransaction(new ExpenseTransaction(200.0, today.minusDays(5), "Deposit", "Savings", "SAVINGS"));

        int highScore = analyzer.computeHealthScore(Collections.singletonList(healthy));
        assertTrue(highScore >= 75 && highScore <= 100, "Healthy account should score >= 75 (got " + highScore + ")");
        assertEquals("Healthy", analyzer.getHealthRating(highScore), "Rating should be Healthy");

        Account atRisk = new Account("At Risk", 100.0, 1000.0,
                new SavingsGoal("Emergency", 5000.0, today, today.plusDays(30)));
        atRisk.addTransaction(new ExpenseTransaction(100.0, today, "Impulse Buy", "Fun", "WANT"));

        int lowScore = analyzer.computeHealthScore(Collections.singletonList(atRisk));
        assertTrue(lowScore >= 0 && lowScore < 45, "Depleted WANT-only account should score < 45 (got " + lowScore + ")");
        assertEquals("At Risk", analyzer.getHealthRating(lowScore), "Rating should be At Risk");
    }

    private static void testAffordabilityTiers() {
        LocalDate today = LocalDate.now();
        FinancialAnalyzer analyzer = new FinancialAnalyzer();
        PurchaseSimulator simulator = new PurchaseSimulator(analyzer);

        assertThrows(IllegalArgumentException.class, () -> new PurchaseSimulator(null));
        assertThrows(IllegalArgumentException.class, () -> simulator.evaluateAffordability(null, 100.0, "NEED"));

        Account wallet = new Account("Wallet", 5000.0, 1000.0,
                new SavingsGoal("Laptop", 5000.0, 5000.0, today.minusDays(10), today.plusDays(20)));
        wallet.addTransaction(new ExpenseTransaction(500.0, today.minusDays(9), "Food", "Food", "NEED"));

        assertThrows(IllegalArgumentException.class, () -> simulator.evaluateAffordability(wallet, 0.0, "NEED"));
        assertThrows(IllegalArgumentException.class, () -> simulator.evaluateAffordability(wallet, 100.0, "INVALID"));

        String safe = simulator.evaluateAffordability(wallet, 200.0, "NEED");
        assertTrue(safe.startsWith("Safe to Buy"), "Expected Safe to Buy, got: " + safe);

        String caution = simulator.evaluateAffordability(wallet, 4200.0, "NEED");
        assertTrue(caution.startsWith("Proceed with Caution"), "Expected Proceed with Caution, got: " + caution);

        String notRecBuffer = simulator.evaluateAffordability(wallet, 4200.0, "WANT");
        assertTrue(notRecBuffer.startsWith("Not Recommended"), "Expected Not Recommended, got: " + notRecBuffer);

        String notRecOverdraft = simulator.evaluateAffordability(wallet, 6000.0, "NEED");
        assertTrue(notRecOverdraft.startsWith("Not Recommended"), "Expected Not Recommended on overdraft");
    }

    private static void testNonDestructiveSimulation() {
        LocalDate today = LocalDate.now();
        FinancialAnalyzer analyzer = new FinancialAnalyzer();
        PurchaseSimulator simulator = new PurchaseSimulator(analyzer);

        SavingsGoal goal = new SavingsGoal("Phone", 4000.0, 1000.0, today.minusDays(5), today.plusDays(25));
        Account original = new Account("Main", 2500.0, 1000.0, goal);
        original.addTransaction(new IncomeTransaction(1000.0, today.minusDays(3), "Allowance", "Home"));
        original.addTransaction(new ExpenseTransaction(500.0, today.minusDays(2), "Meals", "Food", "NEED"));

        double balanceBefore = original.getBalance();
        int txCountBefore = original.getTransactions().size();
        double goalSavedBefore = original.getSavingsGoal().getCurrentSaved();

        String report = simulator.simulateImpact(original, 1800.0, "WANT");
        assertTrue(report.contains("PURCHASE IMPACT SIMULATION"), "Report header missing");
        assertTrue(report.contains("Not Recommended"), "Report should include Not Recommended verdict");

        assertClose(balanceBefore, original.getBalance(), "simulateImpact must never mutate balance");
        assertEquals(txCountBefore, original.getTransactions().size(), "simulateImpact must never mutate ledger");
        assertClose(goalSavedBefore, original.getSavingsGoal().getCurrentSaved(),
                "simulateImpact must never mutate savings goal");

        String overdraftReport = simulator.simulateImpact(original, 9999.0, "NEED");
        assertTrue(overdraftReport.contains("INSUFFICIENT FUNDS"), "Overdraft simulation should report shortfall");
        assertClose(balanceBefore, original.getBalance(), "Overdraft simulation must never mutate balance");
    }

    private static void testPolymorphicReporting() {
        LocalDate today = LocalDate.now();
        FinancialAnalyzer analyzer = new FinancialAnalyzer();
        PurchaseSimulator simulator = new PurchaseSimulator(analyzer);

        Account account = new Account("Cash", 3000.0, 1000.0,
                new SavingsGoal("Books", 1500.0, today, today.plusDays(15)));
        account.addTransaction(new ExpenseTransaction(200.0, today, "Lunch", "Food", "NEED"));
        analyzer.setTrackedAccounts(Collections.singletonList(account));
        simulator.simulateImpact(account, 150.0, "WANT");

        List<FinancialReportable> reportables = Arrays.asList(analyzer, simulator);
        for (FinancialReportable reportable : reportables) {
            String output = reportable.generateReport();
            assertTrue(output != null && !output.isEmpty(), "Polymorphic report must not be empty");
            assertTrue(!output.contains("NaN") && !output.contains("Infinity"), "Report must not contain NaN/Infinity");
        }
        assertTrue(analyzer.generateReport().contains("CENTSENSE FINANCIAL ANALYTICS REPORT"),
                "Analyzer report title missing");
        assertTrue(simulator.generateReport().contains("PURCHASE IMPACT SIMULATION"),
                "Simulator report title missing");
    }

    private static void assertClose(double expected, double actual, String message) {
        if (Math.abs(expected - actual) > EPSILON) {
            throw new AssertionError(message + " (expected: " + expected + ", actual: " + actual + ")");
        }
    }

    private static void assertEquals(Object expected, Object actual, String message) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(message + " (expected: " + expected + ", actual: " + actual + ")");
        }
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void assertThrows(Class<? extends Throwable> expectedType, Runnable action) {
        try {
            action.run();
        } catch (Throwable ex) {
            if (expectedType.isInstance(ex)) {
                return;
            }
            throw new AssertionError(
                    "Expected " + expectedType.getSimpleName() + " but caught " + ex.getClass().getSimpleName(), ex);
        }
        throw new AssertionError("Expected " + expectedType.getSimpleName() + " to be thrown, but nothing was thrown.");
    }
}
