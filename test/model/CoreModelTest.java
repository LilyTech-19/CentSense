package model;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

public class CoreModelTest {

    private static final double EPSILON = 1e-9;

    private static int passedCount = 0;
    private static int failedCount = 0;

    public static void main(String[] args) {
        System.out.println("============================================================");
        System.out.println(" CentSense Core Model Validation & Logic Test Suite");
        System.out.println("============================================================");

        runTest("SavingsGoal validation & boundary rules", CoreModelTest::testSavingsGoalValidation);
        runTest("SavingsGoal exact decimal accumulation & getters", CoreModelTest::testSavingsGoalDecimalPrecision);
        runTest("SavingsGoal completion date estimation edge cases", CoreModelTest::testSavingsGoalEstimationEdgeCases);
        runTest("SavingsGoal copy isolation & formatting", CoreModelTest::testSavingsGoalCopyAndFormatting);

        runTest("Transaction & IncomeTransaction validation & applyToAccount", CoreModelTest::testIncomeTransaction);
        runTest("ExpenseTransaction validation, priority normalization & debit", CoreModelTest::testExpenseTransaction);

        runTest("Account validation, encapsulation & duplicate ID guard", CoreModelTest::testAccountValidationAndGuards);
        runTest("Account floating-point precision & exact depletion", CoreModelTest::testAccountDecimalPrecision);
        runTest("Account overdraft atomicity & overflow protection", CoreModelTest::testAccountOverdraftAndOverflow);
        runTest("Account depositToGoal, buffer readiness & unmodifiable ledger", CoreModelTest::testAccountGoalAndBuffer);
        runTest("Account deepCopy isolation & displaySummary formatting", CoreModelTest::testAccountDeepCopyAndSummary);

        runTest("Multi-account 30-day ledger reconciliation", CoreModelTest::testMultiAccountLedgerReconciliation);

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

    private static void testSavingsGoalValidation() {
        LocalDate today = LocalDate.now();
        LocalDate nextMonth = today.plusDays(30);

        assertThrows(IllegalArgumentException.class, () -> new SavingsGoal(null, 1000.0, today, nextMonth));
        assertThrows(IllegalArgumentException.class, () -> new SavingsGoal("", 1000.0, today, nextMonth));
        assertThrows(IllegalArgumentException.class, () -> new SavingsGoal("   \t\n ", 1000.0, today, nextMonth));

        assertThrows(IllegalArgumentException.class, () -> new SavingsGoal("Goal", 0.0, today, nextMonth));
        assertThrows(IllegalArgumentException.class, () -> new SavingsGoal("Goal", -0.0, today, nextMonth));
        assertThrows(IllegalArgumentException.class, () -> new SavingsGoal("Goal", -500.0, today, nextMonth));
        assertThrows(IllegalArgumentException.class, () -> new SavingsGoal("Goal", Double.NaN, today, nextMonth));
        assertThrows(IllegalArgumentException.class, () -> new SavingsGoal("Goal", Double.POSITIVE_INFINITY, today, nextMonth));
        assertThrows(IllegalArgumentException.class, () -> new SavingsGoal("Goal", Double.NEGATIVE_INFINITY, today, nextMonth));

        assertThrows(IllegalArgumentException.class, () -> new SavingsGoal("Goal", 1000.0, -0.01, today, nextMonth));
        assertThrows(IllegalArgumentException.class, () -> new SavingsGoal("Goal", 1000.0, Double.NaN, today, nextMonth));
        assertThrows(IllegalArgumentException.class, () -> new SavingsGoal("Goal", 1000.0, Double.POSITIVE_INFINITY, today, nextMonth));

        assertThrows(IllegalArgumentException.class, () -> new SavingsGoal("Goal", 1000.0, null, nextMonth));
        assertThrows(IllegalArgumentException.class, () -> new SavingsGoal("Goal", 1000.0, today, null));
        assertThrows(IllegalArgumentException.class, () -> new SavingsGoal("Goal", 1000.0, today, today.minusDays(1)));

        SavingsGoal sameDay = new SavingsGoal("  Emergency Fund  ", 2000.0, -0.0, today, today);
        assertEquals("Emergency Fund", sameDay.getGoalName(), "Goal name should be trimmed");
        assertPositiveZero(sameDay.getCurrentSaved(), "Negative zero currentSaved must normalize to +0.0");
        assertEquals(today, sameDay.getStartDate(), "Start date mismatch");
        assertEquals(today, sameDay.getDeadlineDate(), "Same-day deadline should be permitted");

        assertThrows(IllegalArgumentException.class, () -> sameDay.setGoalName("   "));
        assertThrows(IllegalArgumentException.class, () -> sameDay.setTargetAmount(0.0));
        assertThrows(IllegalArgumentException.class, () -> sameDay.setTargetAmount(-10.0));
        assertThrows(IllegalArgumentException.class, () -> sameDay.setTargetAmount(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> sameDay.setDeadlineDate(null));
        assertThrows(IllegalArgumentException.class, () -> sameDay.setDeadlineDate(today.minusDays(1)));

        sameDay.setGoalName("  New Goal  ");
        sameDay.setTargetAmount(3000.0);
        sameDay.setDeadlineDate(today.plusDays(15));
        assertEquals("New Goal", sameDay.getGoalName(), "Updated goal name mismatch");
        assertClose(3000.0, sameDay.getTargetAmount(), "Updated target amount mismatch");
        assertEquals(today.plusDays(15), sameDay.getDeadlineDate(), "Updated deadline mismatch");

        assertThrows(IllegalArgumentException.class, () -> sameDay.addFunds(0.0));
        assertThrows(IllegalArgumentException.class, () -> sameDay.addFunds(-1.0));
        assertThrows(IllegalArgumentException.class, () -> sameDay.addFunds(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> sameDay.addFunds(Double.POSITIVE_INFINITY));

        SavingsGoal nearMax = new SavingsGoal("Max", 1000.0, Double.MAX_VALUE, today, nextMonth);
        assertThrows(ArithmeticException.class, () -> nearMax.addFunds(Double.MAX_VALUE));
        assertEquals(Double.MAX_VALUE, nearMax.getCurrentSaved(), "Failed overflow addFunds must preserve currentSaved");
    }

    private static void testSavingsGoalDecimalPrecision() {
        LocalDate today = LocalDate.now();
        SavingsGoal goal = new SavingsGoal("Decimal Precision", 1.00, today.minusDays(5), today.plusDays(20));

        for (int i = 0; i < 10; i++) {
            goal.addFunds(0.10);
        }

        assertEquals(1.0, goal.getCurrentSaved(), "Ten deposits of 0.10 must equal exact 1.0");
        assertPositiveZero(goal.getRemainingAmount(), "Remaining amount must be exact +0.0");
        assertClose(100.0, goal.getCompletionPercentage(), "Completion percentage must be 100.0%");
        assertEquals(today, goal.estimateCompletionDate(), "Completed goal should estimate today");
    }

    private static void testSavingsGoalEstimationEdgeCases() {
        LocalDate today = LocalDate.now();

        SavingsGoal zeroSaved = new SavingsGoal("Zero", 1000.0, today.minusDays(3), today.plusDays(30));
        assertTrue(zeroSaved.estimateCompletionDate() == null, "Zero saved must return null estimate");

        SavingsGoal startedToday = new SavingsGoal("Today", 1000.0, today, today.plusDays(30));
        startedToday.addFunds(200.0);
        assertEquals(today.plusDays(4), startedToday.estimateCompletionDate(),
                "200/day with 800 remaining should estimate +4 days");

        SavingsGoal pastStart = new SavingsGoal("Past", 1000.0, today.minusDays(10), today.plusDays(30));
        pastStart.addFunds(500.0);
        assertEquals(today.plusDays(10), pastStart.estimateCompletionDate(),
                "10 days elapsed with 500 saved should estimate +10 days");

        SavingsGoal futureStart = new SavingsGoal("Future", 1000.0, today.plusDays(5), today.plusDays(30));
        futureStart.addFunds(250.0);
        assertEquals(today.plusDays(3), futureStart.estimateCompletionDate(),
                "Future startDate should clamp elapsed days to 1");

        futureStart.addFunds(1200.0);
        assertPositiveZero(futureStart.getRemainingAmount(), "Over-funded remaining must clamp to 0");
        assertClose(100.0, futureStart.getCompletionPercentage(), "Over-funded percentage must clamp to 100");
        assertEquals(today, futureStart.estimateCompletionDate(), "Over-funded goal should estimate today");

        SavingsGoal loweredTarget = new SavingsGoal("Lowered", 2000.0, 1000.0, today.minusDays(2), today.plusDays(10));
        loweredTarget.setTargetAmount(800.0);
        assertPositiveZero(loweredTarget.getRemainingAmount(), "Remaining must clamp to 0 when target < saved");
        assertClose(100.0, loweredTarget.getCompletionPercentage(), "Percentage must clamp to 100 when target < saved");
        assertEquals(today, loweredTarget.estimateCompletionDate(), "Goal with target < saved should estimate today");

        SavingsGoal ultraSlow = new SavingsGoal("Ultra Slow", 1e12, 0.01, today.minusYears(10), today.plusYears(20));
        assertTrue(ultraSlow.estimateCompletionDate() == null,
                "Overflow beyond LocalDate.MAX must return null safely");
    }

    private static void testSavingsGoalCopyAndFormatting() {
        LocalDate today = LocalDate.now();
        SavingsGoal original = new SavingsGoal("Bike Fund", 5000.0, 1000.0, today.minusDays(5), today.plusDays(25));
        SavingsGoal copy = original.copy();

        copy.setGoalName("Mutated Copy");
        copy.setTargetAmount(9000.0);
        copy.addFunds(500.0);
        copy.setDeadlineDate(today.plusDays(60));

        assertEquals("Bike Fund", original.getGoalName(), "Original name must remain unchanged");
        assertClose(5000.0, original.getTargetAmount(), "Original target must remain unchanged");
        assertClose(1000.0, original.getCurrentSaved(), "Original saved must remain unchanged");
        assertEquals(today.plusDays(25), original.getDeadlineDate(), "Original deadline must remain unchanged");

        String text = original.toString();
        assertTrue(text.contains("Bike Fund") && text.contains("PHP"), "toString should format goal details");
        assertNoBadTokens(text, "SavingsGoal.toString()");
    }

    private static void testIncomeTransaction() {
        LocalDate today = LocalDate.now();

        assertThrows(IllegalArgumentException.class, () -> new IncomeTransaction(null, 100.0, today, "Desc", "Job"));
        assertThrows(IllegalArgumentException.class, () -> new IncomeTransaction("  ", 100.0, today, "Desc", "Job"));
        assertThrows(IllegalArgumentException.class, () -> new IncomeTransaction("ID1", 0.0, today, "Desc", "Job"));
        assertThrows(IllegalArgumentException.class, () -> new IncomeTransaction("ID1", -0.0, today, "Desc", "Job"));
        assertThrows(IllegalArgumentException.class, () -> new IncomeTransaction("ID1", -50.0, today, "Desc", "Job"));
        assertThrows(IllegalArgumentException.class, () -> new IncomeTransaction("ID1", Double.NaN, today, "Desc", "Job"));
        assertThrows(IllegalArgumentException.class, () -> new IncomeTransaction("ID1", Double.POSITIVE_INFINITY, today, "Desc", "Job"));
        assertThrows(IllegalArgumentException.class, () -> new IncomeTransaction("ID1", Double.NEGATIVE_INFINITY, today, "Desc", "Job"));
        assertThrows(IllegalArgumentException.class, () -> new IncomeTransaction("ID1", 100.0, null, "Desc", "Job"));
        assertThrows(IllegalArgumentException.class, () -> new IncomeTransaction("ID1", 100.0, today, null, "Job"));
        assertThrows(IllegalArgumentException.class, () -> new IncomeTransaction("ID1", 100.0, today, "   ", "Job"));
        assertThrows(IllegalArgumentException.class, () -> new IncomeTransaction("ID1", 100.0, today, "Desc", null));
        assertThrows(IllegalArgumentException.class, () -> new IncomeTransaction("ID1", 100.0, today, "Desc", "   "));

        IncomeTransaction tx1 = new IncomeTransaction(500.0, today, "  Tutoring  ", "  Client A  ");
        IncomeTransaction tx2 = new IncomeTransaction(250.0, today, "Bonus", "Client B");
        assertTrue(tx1.getTransactionId().startsWith("INC-"), "Auto-generated income ID must start with INC-");
        assertTrue(!tx1.getTransactionId().equals(tx2.getTransactionId()), "Auto-generated IDs must be distinct");
        assertEquals("Tutoring", tx1.getDescription(), "Description must be trimmed");
        assertEquals("Client A", tx1.getSource(), "Source must be trimmed");

        assertThrows(IllegalArgumentException.class, () -> tx1.applyToAccount(null));

        Account account = new Account("Wallet", 100.0, 50.0, new SavingsGoal("G", 1000.0, today, today.plusDays(10)));
        tx1.applyToAccount(account);
        assertClose(600.0, account.getBalance(), "IncomeTransaction.applyToAccount should credit balance");

        String summary = tx1.getSummary();
        assertTrue(summary.contains("INCOME") && summary.contains("+PHP") && summary.contains("Tutoring")
                && summary.contains("Client A"), "Income summary missing expected fields");
        assertEquals(summary, tx1.toString(), "toString() must match getSummary()");
    }

    private static void testExpenseTransaction() {
        LocalDate today = LocalDate.now();

        assertThrows(IllegalArgumentException.class, () -> new ExpenseTransaction(null, 50.0, today, "Desc", "Food", "NEED"));
        assertThrows(IllegalArgumentException.class, () -> new ExpenseTransaction("  ", 50.0, today, "Desc", "Food", "NEED"));
        assertThrows(IllegalArgumentException.class, () -> new ExpenseTransaction("E1", 0.0, today, "Desc", "Food", "NEED"));
        assertThrows(IllegalArgumentException.class, () -> new ExpenseTransaction("E1", -0.0, today, "Desc", "Food", "NEED"));
        assertThrows(IllegalArgumentException.class, () -> new ExpenseTransaction("E1", -10.0, today, "Desc", "Food", "NEED"));
        assertThrows(IllegalArgumentException.class, () -> new ExpenseTransaction("E1", Double.NaN, today, "Desc", "Food", "NEED"));
        assertThrows(IllegalArgumentException.class, () -> new ExpenseTransaction("E1", Double.POSITIVE_INFINITY, today, "Desc", "Food", "NEED"));
        assertThrows(IllegalArgumentException.class, () -> new ExpenseTransaction("E1", 50.0, null, "Desc", "Food", "NEED"));
        assertThrows(IllegalArgumentException.class, () -> new ExpenseTransaction("E1", 50.0, today, "  ", "Food", "NEED"));
        assertThrows(IllegalArgumentException.class, () -> new ExpenseTransaction("E1", 50.0, today, "Desc", null, "NEED"));
        assertThrows(IllegalArgumentException.class, () -> new ExpenseTransaction("E1", 50.0, today, "Desc", "  ", "NEED"));
        assertThrows(IllegalArgumentException.class, () -> new ExpenseTransaction("E1", 50.0, today, "Desc", "Food", null));
        assertThrows(IllegalArgumentException.class, () -> new ExpenseTransaction("E1", 50.0, today, "Desc", "Food", "   "));

        assertThrows(IllegalArgumentException.class, () -> new ExpenseTransaction(50.0, today, "Desc", "Food", "LUXURY"));
        assertThrows(IllegalArgumentException.class, () -> new ExpenseTransaction(50.0, today, "Desc", "Food", "NEEDS"));
        assertThrows(IllegalArgumentException.class, () -> new ExpenseTransaction(50.0, today, "Desc", "Food", "WANTS"));

        ExpenseTransaction needTx = new ExpenseTransaction(50.0, today, " Rice ", " Food ", "need");
        ExpenseTransaction wantTx = new ExpenseTransaction(50.0, today, "Snack", "Drinks", " WaNt ");
        ExpenseTransaction savingsTx = new ExpenseTransaction(50.0, today, "Vault", "Savings", "savings");

        assertTrue(needTx.getTransactionId().startsWith("EXP-"), "Auto-generated expense ID must start with EXP-");
        assertEquals("Rice", needTx.getDescription(), "Description must be trimmed");
        assertEquals("Food", needTx.getCategory(), "Category must be trimmed");
        assertEquals(ExpenseTransaction.PRIORITY_NEED, needTx.getPriorityTag(), "need -> NEED");
        assertEquals(ExpenseTransaction.PRIORITY_WANT, wantTx.getPriorityTag(), " WaNt  -> WANT");
        assertEquals(ExpenseTransaction.PRIORITY_SAVINGS, savingsTx.getPriorityTag(), "savings -> SAVINGS");

        assertThrows(IllegalArgumentException.class, () -> needTx.applyToAccount(null));

        Account account = new Account("Wallet", 75.0, 20.0, new SavingsGoal("G", 1000.0, today, today.plusDays(10)));
        needTx.applyToAccount(account);
        assertClose(25.0, account.getBalance(), "ExpenseTransaction.applyToAccount should debit balance");
        assertThrows(IllegalStateException.class, () -> wantTx.applyToAccount(account));
        assertClose(25.0, account.getBalance(), "Failed debit must preserve balance");

        String summary = needTx.getSummary();
        assertTrue(summary.contains("EXPENSE") && summary.contains("-PHP") && summary.contains("Food")
                && summary.contains("NEED"), "Expense summary missing expected fields");
        assertEquals(summary, needTx.toString(), "toString() must match getSummary()");
    }

    private static void testAccountValidationAndGuards() {
        LocalDate today = LocalDate.now();
        SavingsGoal goal = new SavingsGoal("Goal", 1000.0, today, today.plusDays(10));

        assertThrows(IllegalArgumentException.class, () -> new Account(null, "Cash", 0.0, 0.0, goal));
        assertThrows(IllegalArgumentException.class, () -> new Account("  ", "Cash", 0.0, 0.0, goal));
        assertThrows(IllegalArgumentException.class, () -> new Account("A1", null, 0.0, 0.0, goal));
        assertThrows(IllegalArgumentException.class, () -> new Account("A1", "   ", 0.0, 0.0, goal));
        assertThrows(IllegalArgumentException.class, () -> new Account("A1", "Cash", -0.01, 0.0, goal));
        assertThrows(IllegalArgumentException.class, () -> new Account("A1", "Cash", Double.NaN, 0.0, goal));
        assertThrows(IllegalArgumentException.class, () -> new Account("A1", "Cash", Double.POSITIVE_INFINITY, 0.0, goal));
        assertThrows(IllegalArgumentException.class, () -> new Account("A1", "Cash", 0.0, -1.0, goal));
        assertThrows(IllegalArgumentException.class, () -> new Account("A1", "Cash", 0.0, Double.NaN, goal));
        assertThrows(IllegalArgumentException.class, () -> new Account("A1", "Cash", 0.0, Double.POSITIVE_INFINITY, goal));
        assertThrows(IllegalArgumentException.class, () -> new Account("A1", "Cash", 0.0, 0.0, null));

        Account zeroAccount = new Account("  ACC-ZERO ", "  Cash Wallet ", -0.0, -0.0, goal);
        assertEquals("ACC-ZERO", zeroAccount.getAccountId(), "Account ID should be trimmed");
        assertEquals("Cash Wallet", zeroAccount.getAccountName(), "Account name should be trimmed");
        assertPositiveZero(zeroAccount.getBalance(), "-0.0 balance must normalize to +0.0");
        assertPositiveZero(zeroAccount.getEmergencyBuffer(), "-0.0 buffer must normalize to +0.0");

        assertThrows(IllegalArgumentException.class, () -> zeroAccount.setAccountName(" "));
        assertThrows(IllegalArgumentException.class, () -> zeroAccount.setEmergencyBuffer(-5.0));
        assertThrows(IllegalArgumentException.class, () -> zeroAccount.setEmergencyBuffer(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> zeroAccount.setSavingsGoal(null));
        assertThrows(IllegalArgumentException.class, () -> zeroAccount.addTransaction(null));

        IncomeTransaction inc1 = new IncomeTransaction("DUP-001", 500.0, today, "First", "Job");
        IncomeTransaction incDup = new IncomeTransaction("DUP-001", 999.0, today, "Duplicate", "Job");
        zeroAccount.addTransaction(inc1);
        assertThrows(IllegalArgumentException.class, () -> zeroAccount.addTransaction(incDup));
        assertEquals(1, zeroAccount.getTransactions().size(), "Duplicate transaction must not be appended");
        assertClose(500.0, zeroAccount.getBalance(), "Duplicate transaction must not alter balance");
    }

    private static void testAccountDecimalPrecision() {
        LocalDate today = LocalDate.now();

        Account a1 = new Account("A1", 0.30, 0.0, new SavingsGoal("G1", 100.0, today, today.plusDays(10)));
        a1.addTransaction(new ExpenseTransaction(0.10, today, "Item 1", "Misc", "NEED"));
        a1.addTransaction(new ExpenseTransaction(0.20, today, "Item 2", "Misc", "NEED"));
        assertPositiveZero(a1.getBalance(), "0.30 - 0.10 - 0.20 must be exact +0.0");

        Account a2 = new Account("A2", 100.00, 0.0, new SavingsGoal("G2", 100.0, today, today.plusDays(10)));
        a2.addTransaction(new ExpenseTransaction(33.33, today, "Part 1", "Bills", "NEED"));
        a2.addTransaction(new ExpenseTransaction(33.33, today, "Part 2", "Bills", "NEED"));
        a2.addTransaction(new ExpenseTransaction(33.34, today, "Part 3", "Bills", "NEED"));
        assertPositiveZero(a2.getBalance(), "100.00 - 33.33 - 33.33 - 33.34 must be exact +0.0");

        Account a3 = new Account("A3", 0.00, 0.0, new SavingsGoal("G3", 100.0, today, today.plusDays(10)));
        for (int i = 0; i < 10; i++) {
            a3.addTransaction(new IncomeTransaction(0.10, today, "Coin " + i, "Jar"));
        }
        assertClose(1.00, a3.getBalance(), "Ten 0.10 credits must equal 1.00");
        a3.addTransaction(new ExpenseTransaction(1.00, today, "Full Spend", "Snack", "WANT"));
        assertPositiveZero(a3.getBalance(), "Full depletion after 10 * 0.10 must be exact +0.0");
    }

    private static void testAccountOverdraftAndOverflow() {
        LocalDate today = LocalDate.now();
        Account account = new Account("Wallet", 100.00, 50.0, new SavingsGoal("G", 500.0, today, today.plusDays(10)));
        account.addTransaction(new IncomeTransaction(50.00, today, "Top-up", "Gift"));
        int txBefore = account.getTransactions().size();

        assertThrows(IllegalStateException.class,
                () -> account.addTransaction(new ExpenseTransaction(150.01, today, "Too Much", "Tech", "WANT")));
        assertClose(150.00, account.getBalance(), "Failed 1-centavo overdraft must preserve balance");
        assertEquals(txBefore, account.getTransactions().size(), "Failed overdraft must not add to ledger");

        Account huge = new Account("Huge", Double.MAX_VALUE, 0.0, new SavingsGoal("G2", 100.0, today, today.plusDays(10)));
        assertThrows(ArithmeticException.class,
                () -> huge.addTransaction(new IncomeTransaction(Double.MAX_VALUE, today, "Overflow", "Test")));
        assertEquals(Double.MAX_VALUE, huge.getBalance(), "Failed overflow must preserve balance");
        assertEquals(0, huge.getTransactions().size(), "Failed overflow must not append transaction");
    }

    private static void testAccountGoalAndBuffer() {
        LocalDate today = LocalDate.now();
        SavingsGoal goal = new SavingsGoal("Tuition", 1000.0, today.minusDays(2), today.plusDays(30));
        Account account = new Account("Savings", 1000.0, 1000.0, goal);

        assertTrue(account.isEmergencyBufferMet(), "Buffer equal to balance should be met");
        assertPositiveZero(account.getEmergencyBufferGap(), "Buffer gap should be +0.0 when equal");

        assertThrows(IllegalArgumentException.class, () -> account.depositToGoal(0.0));
        assertThrows(IllegalArgumentException.class, () -> account.depositToGoal(-50.0));
        assertThrows(IllegalArgumentException.class, () -> account.depositToGoal(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> account.depositToGoal(Double.POSITIVE_INFINITY));

        assertThrows(IllegalStateException.class, () -> account.depositToGoal(1000.01));
        assertClose(1000.0, account.getBalance(), "Failed depositToGoal must preserve balance");
        assertEquals(0, account.getTransactions().size(), "Failed depositToGoal must not log transaction");
        assertPositiveZero(goal.getCurrentSaved(), "Failed depositToGoal must not mutate SavingsGoal");

        account.depositToGoal(400.0);
        assertClose(600.0, account.getBalance(), "Balance after 400 deposit should be 600");
        assertClose(400.0, goal.getCurrentSaved(), "Goal saved should be 400");
        assertTrue(!account.isEmergencyBufferMet(), "Buffer should not be met when balance < buffer");
        assertClose(400.0, account.getEmergencyBufferGap(), "Buffer gap should be 400.0");

        account.depositToGoal(600.0);
        assertPositiveZero(account.getBalance(), "Full balance deposit should leave +0.0");
        assertClose(1000.0, goal.getCurrentSaved(), "Goal should reach 1000.0");
        assertPositiveZero(goal.getRemainingAmount(), "Goal remaining should be +0.0");
        assertClose(100.0, goal.getCompletionPercentage(), "Goal completion should be 100%");

        account.addTransaction(new IncomeTransaction(500.0, today, "Bonus", "Work"));
        account.depositToGoal(250.0);
        assertClose(1250.0, goal.getCurrentSaved(), "Over-funding goal should preserve total saved");
        assertPositiveZero(goal.getRemainingAmount(), "Over-funded goal remaining must remain 0");
        assertClose(100.0, goal.getCompletionPercentage(), "Over-funded goal percentage must clamp at 100");

        List<Transaction> ledger = account.getTransactions();
        assertEquals(4, ledger.size(), "Expected 4 transactions (3 deposits + 1 income)");
        assertThrows(UnsupportedOperationException.class, () -> ledger.add(
                new IncomeTransaction(10.0, today, "Bypass", "Hack")));
        assertThrows(UnsupportedOperationException.class, () -> ledger.remove(0));
        assertThrows(UnsupportedOperationException.class, ledger::clear);
    }

    private static void testAccountDeepCopyAndSummary() {
        LocalDate today = LocalDate.now();
        Account emptyAccount = new Account("Empty", 0.0, 0.0, new SavingsGoal("Zero Goal", 500.0, today, today.plusDays(5)));
        Account emptyCopy = emptyAccount.deepCopy();
        assertPositiveZero(emptyCopy.getBalance(), "Copied empty balance must be +0.0");
        assertEquals(0, emptyCopy.getTransactions().size(), "Copied empty ledger must be empty");

        emptyAccount.setAccountName("Original");
        emptyAccount.setEmergencyBuffer(300.0);
        emptyAccount.addTransaction(new IncomeTransaction(400.0, today, "Seed", "Pocket"));
        emptyAccount.depositToGoal(100.0);

        Account copy = emptyAccount.deepCopy();
        copy.setAccountName("Simulated");
        copy.setEmergencyBuffer(999.0);
        copy.addTransaction(new ExpenseTransaction(50.0, today, "Sim Buy", "Fun", "WANT"));
        copy.depositToGoal(50.0);

        assertEquals("Original", emptyAccount.getAccountName(), "Original name must remain untouched");
        assertClose(300.0, emptyAccount.getEmergencyBuffer(), "Original buffer must remain untouched");
        assertClose(300.0, emptyAccount.getBalance(), "Original balance must remain untouched");
        assertEquals(2, emptyAccount.getTransactions().size(), "Original ledger size must remain 2");
        assertClose(100.0, emptyAccount.getSavingsGoal().getCurrentSaved(), "Original goal must remain 100");

        assertEquals("Simulated", copy.getAccountName(), "Copy name mismatch");
        assertClose(999.0, copy.getEmergencyBuffer(), "Copy buffer mismatch");
        assertClose(200.0, copy.getBalance(), "Copy balance mismatch");
        assertEquals(4, copy.getTransactions().size(), "Copy ledger size should be 4");
        assertClose(150.0, copy.getSavingsGoal().getCurrentSaved(), "Copy goal should be 150");

        String zeroOutput = captureStdout(emptyCopy::displaySummary);
        assertTrue(zeroOutput.contains("Empty") && zeroOutput.contains("N/A (No pace yet)"),
                "Zero-state summary missing expected text");
        assertNoBadTokens(zeroOutput, "Zero-state displaySummary()");

        String activeOutput = captureStdout(emptyAccount::displaySummary);
        assertTrue(activeOutput.contains("Original") && activeOutput.contains("READY (Buffer met)"),
                "Active summary missing expected text");
        assertNoBadTokens(activeOutput, "Active displaySummary()");
    }

    private static void testMultiAccountLedgerReconciliation() {
        LocalDate start = LocalDate.now().minusDays(29);
        Account cash = new Account("Cash Wallet", 500.00, 1000.00,
                new SavingsGoal("Field Trip", 3000.00, start, start.plusDays(60)));
        Account digital = new Account("GCash", 1250.50, 2000.00,
                new SavingsGoal("Emergency", 5000.00, start, start.plusDays(90)));

        cash.addTransaction(new IncomeTransaction(2000.00, start.plusDays(1), "Weekly Allowance", "Parents"));
        cash.addTransaction(new ExpenseTransaction(125.75, start.plusDays(2), "Meal", "Food", "NEED"));
        cash.addTransaction(new ExpenseTransaction(89.25, start.plusDays(4), "Milk Tea", "Drinks", "WANT"));
        cash.depositToGoal(500.00);
        cash.addTransaction(new IncomeTransaction(350.50, start.plusDays(8), "Tutoring", "Peer"));
        cash.addTransaction(new ExpenseTransaction(64.50, start.plusDays(12), "Jeepney", "Transport", "NEED"));

        digital.addTransaction(new IncomeTransaction(1500.00, start.plusDays(3), "Freelance", "Design"));
        digital.addTransaction(new ExpenseTransaction(299.99, start.plusDays(6), "Mobile Load", "Utilities", "NEED"));
        digital.addTransaction(new ExpenseTransaction(450.51, start.plusDays(15), "Game Credits", "Leisure", "WANT"));
        digital.depositToGoal(750.00);
        digital.addTransaction(new ExpenseTransaction(120.00, start.plusDays(25), "Printing", "School", "NEED"));

        verifyReconciliation(cash, 500.00);
        verifyReconciliation(digital, 1250.50);
    }

    private static void verifyReconciliation(Account account, double initialBalance) {
        BigDecimal totalIncome = BigDecimal.ZERO;
        BigDecimal totalExpenses = BigDecimal.ZERO;

        for (Transaction tx : account.getTransactions()) {
            BigDecimal amt = BigDecimal.valueOf(tx.getAmount());
            if (tx instanceof IncomeTransaction) {
                totalIncome = totalIncome.add(amt);
            } else if (tx instanceof ExpenseTransaction) {
                totalExpenses = totalExpenses.add(amt);
            } else {
                throw new AssertionError("Unexpected Transaction subtype: " + tx.getClass().getName());
            }
        }

        BigDecimal expected = BigDecimal.valueOf(initialBalance).add(totalIncome).subtract(totalExpenses);
        assertEquals(expected.doubleValue(), account.getBalance(),
                "Ledger reconciliation failed for " + account.getAccountName());
    }

    private static String captureStdout(Runnable action) {
        PrintStream originalOut = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (PrintStream capture = new PrintStream(buffer, true, StandardCharsets.UTF_8)) {
            System.setOut(capture);
            action.run();
        } finally {
            System.setOut(originalOut);
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }

    private static void assertNoBadTokens(String text, String context) {
        assertTrue(!text.contains("NaN"), context + " must not contain NaN");
        assertTrue(!text.contains("Infinity"), context + " must not contain Infinity");
        assertTrue(!text.contains("-0.00"), context + " must not contain -0.00");
    }

    private static void assertPositiveZero(double actual, String message) {
        assertTrue(Double.doubleToRawLongBits(actual) == Double.doubleToRawLongBits(0.0),
                message + " (actual: " + actual + ")");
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
