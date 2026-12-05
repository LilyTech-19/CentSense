import analytics.FinancialAnalyzer;
import analytics.FinancialReportable;
import analytics.PurchaseSimulator;
import model.Account;
import model.ExpenseTransaction;
import model.IncomeTransaction;
import model.SavingsGoal;
import model.Transaction;
import storage.StorageManager;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Scanner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Main {

    private static final String RESET = "\u001B[0m";
    private static final String BOLD = "\u001B[1m";

    private static final String FROST_WHITE = fg(245, 250, 252);
    private static final String ICE_PRIMARY = fg(210, 234, 241);
    private static final String ICE_SOFT = fg(189, 224, 234);
    private static final String GLACIER = fg(152, 207, 223);
    private static final String CERULEAN_LIGHT = fg(114, 189, 211);
    private static final String CERULEAN_MID = fg(83, 175, 201);
    private static final String BORDER_OUTER = fg(60, 162, 192);
    private static final String TEXT_MUTED = fg(46, 126, 149);
    private static final String BORDER_INNER = fg(30, 84, 99);

    private static final String STATUS_GOOD = fg(110, 231, 183);
    private static final String STATUS_WARN = fg(252, 211, 77);
    private static final String STATUS_DANGER = fg(251, 113, 133);

    private static final int BOX_WIDTH = 68;
    private static final int INNER_WIDTH = BOX_WIDTH - 4;
    private static final Pattern ANSI_PATTERN = Pattern.compile("\\u001B\\[[;\\d]*m");

    private final Scanner scanner;
    private final StorageManager storageManager;
    private final FinancialAnalyzer analyzer;
    private final PurchaseSimulator simulator;
    private final List<Account> accounts;

    public Main(Scanner scanner, StorageManager storageManager) {
        this.scanner = scanner;
        this.storageManager = storageManager;
        this.analyzer = new FinancialAnalyzer();
        this.simulator = new PurchaseSimulator(analyzer);
        this.accounts = loadInitialAccounts(storageManager);
        this.analyzer.setTrackedAccounts(this.accounts);
    }

    private static String fg(int r, int g, int b) {
        return "\u001B[38;2;" + r + ";" + g + ";" + b + "m";
    }

    static void main(String[] args) {
        String dataPath = resolveDataPath(args);
        try (Scanner scanner = new Scanner(System.in)) {
            StorageManager storage = new StorageManager(dataPath);
            Main app = new Main(scanner, storage);
            app.run();
        }
    }

    private static String resolveDataPath(String[] args) {
        if (args != null) {
            for (int i = 0; i < args.length - 1; i++) {
                if ("--data".equals(args[i]) && !args[i + 1].trim().isEmpty()) {
                    return args[i + 1].trim();
                }
            }
        }
        return StorageManager.DEFAULT_FILE_PATH;
    }

    private static List<Account> loadInitialAccounts(StorageManager storage) {
        try {
            return storage.loadData();
        } catch (RuntimeException ex) {
            System.out.println(STATUS_WARN + "[WARNING]" + RESET + " " + ICE_SOFT + "Could not load saved data: " + ex.getMessage() + RESET);
            System.out.println(STATUS_WARN + "[WARNING]" + RESET + " " + ICE_SOFT + "Starting with an empty workspace." + RESET);
            return new ArrayList<>();
        }
    }

    private void run() {
        boolean running = true;
        boolean isFirstRender = true;
        while (running) {
            if (!isFirstRender || System.console() != null) clearScreen();
            isFirstRender = false;
            printWelcomeBanner();
            printMainMenu();
            String choice = readLine(CERULEAN_LIGHT + "> " + RESET + BOLD + ICE_PRIMARY + "Select option (0-9): " + RESET);
            if (choice == null)
            {
                saveSilently();
                break;
            }
            switch (choice.trim()) {
                case "1" -> runSubScreen(this::showDashboard);
                case "2" -> manageAccountsMenu();
                case "3" -> runSubScreen(this::logIncomeTransaction);
                case "4" -> runSubScreen(this::logExpenseTransaction);
                case "5" -> runSubScreen(this::depositToSavingsGoal);
                case "6" -> runNeedWantAnalyzerMenu();
                case "7" -> runRunwayCountdownMenu();
                case "8" -> runSubScreen(this::runPurchaseSimulatorFlow);
                case "9" -> runSubScreen(this::generatePolymorphicReports);
                case "0" -> {
                    saveSilently();
                    System.out.println();
                    printSuccess("Data saved to " + storageManager.getFilePath() + ". Goodbye!");
                    running = false;
                }
                default -> {
                    System.out.println();
                    printError("Invalid option. Please enter a number from 0 to 9.");
                    pauseForEnter();
                }
            }
        }
    }

    private void printWelcomeBanner() {
        BigDecimal totalBalance = calculateTotalBalance();
        printBoxTopPlain();
        printBoxCenteredRow(BOLD + ICE_PRIMARY + "CENTSENSE" + RESET + ICE_SOFT + "  |  Personal Financial Tracker & Budget Monitor" + RESET);
        printBoxCenteredRow(GLACIER + "University of Cebu - Banilad  |  Object-Oriented Programming" + RESET);
        printBoxDivider();
        printBoxRow(String.format(
                "%sWallets:%s %s%d%s   %s|%s   %sTotal Balance:%s %sPHP %,.2f%s",
                GLACIER, RESET,
                BOLD + FROST_WHITE, accounts.size(), RESET,
                BORDER_INNER, RESET,
                GLACIER, RESET,
                BOLD + STATUS_GOOD, totalBalance.doubleValue(), RESET));
        printBoxRow(TEXT_MUTED + "Storage: " + storageManager.getFilePath() + RESET);
    }

    private void printMainMenu() {
        printBoxTop("MAIN MENU");
        printBoxRow(BOLD + CERULEAN_MID + "LEDGER & WALLETS" + RESET);
        printMenuOption(1, "Dashboard Overview");
        printMenuOption(2, "Manage Accounts / Wallets");
        printMenuOption(3, "Log Income Transaction");
        printMenuOption(4, "Log Expense Transaction");
        printMenuOption(5, "Deposit to Savings Goal");
        printBoxDivider();
        printBoxRow(BOLD + CERULEAN_MID + "ANALYTICS & SIMULATOR" + RESET);
        printMenuOption(6, "Need vs. Want Ratio Analyzer & Target Ratios");
        printMenuOption(7, "Allowance Runway Countdown (Wallet Fuel Gauge)");
        printMenuOption(8, "Should I Buy This? Affordability & Impact Simulator");
        printMenuOption(9, "Generate Financial Reports");
        printBoxDivider();
        printBoxRow("  " + BOLD + STATUS_DANGER + "[0]" + RESET + " " + ICE_SOFT + "Save & Exit" + RESET);
        printBoxBottom();
    }

    private void showDashboard() {
        printBoxTop("CENTSENSE DASHBOARD");
        if (accounts.isEmpty()) {
            printBoxRow(STATUS_WARN + "No accounts yet." + RESET + " " + ICE_SOFT + "Use " + BOLD + CERULEAN_LIGHT + "[2] Manage Accounts" + RESET + ICE_SOFT + " to create one." + RESET);
            printBoxBottom();
            return;
        }

        analyzer.setTrackedAccounts(accounts);
        BigDecimal totalBalance = calculateTotalBalance();
        int healthScore = analyzer.computeHealthScore(accounts);
        int streak = analyzer.calculateNoSpendStreak(accounts);
        Map<String, Double> ratio = analyzer.calculateNeedWantRatio(accounts);

        double needPct = ratio.get(ExpenseTransaction.PRIORITY_NEED);
        double wantPct = ratio.get(ExpenseTransaction.PRIORITY_WANT);
        double savPct = ratio.get(ExpenseTransaction.PRIORITY_SAVINGS);
        boolean wantOver = analyzer.isWantSpendingOverTarget(ratio);

        printBoxRow(String.format(
                "%sTotal Balance   :%s %sPHP %,.2f%s %s(%d wallet(s))%s",
                GLACIER, RESET,
                BOLD + FROST_WHITE, totalBalance.doubleValue(), RESET,
                ICE_SOFT, accounts.size(), RESET));
        printBoxRow(GLACIER + "Health Score    : " + RESET + renderHealthMeter(healthScore));
        printBoxRow(GLACIER + "No-Spend Streak : " + RESET
                + BOLD + CERULEAN_LIGHT + streak + " day(s)" + RESET
                + " " + ICE_SOFT + "without WANT spending" + RESET);
        printBoxDivider();
        printBoxRow(String.format(
                "%sNeed/Want/Sav   :%s %s%.1f%%%s / %s%.1f%%%s / %s%.1f%%%s  %s(Target: %.0f/%.0f/%.0f)%s",
                GLACIER, RESET,
                CERULEAN_LIGHT, needPct, RESET,
                wantOver ? STATUS_DANGER : STATUS_WARN, wantPct, RESET,
                STATUS_GOOD, savPct, RESET,
                TEXT_MUTED, analyzer.getTargetNeedRatio(), analyzer.getTargetWantRatio(), analyzer.getTargetSavingsRatio(), RESET));

        if (wantOver) {
            printBoxRow(STATUS_DANGER + "[ALERT] Discretionary WANT spending exceeds your target!" + RESET);
        }

        printBoxDivider();
        printBoxRow(BOLD + ICE_PRIMARY + String.format("%-16s %-13s %-13s %-17s", "WALLET", "BALANCE", "RUNWAY", "GOAL PROGRESS") + RESET);
        printBoxDivider();

        for (Account account : accounts) {
            int runway = analyzer.calculateRunwayDays(account);
            String tier = analyzer.getRunwayWarningTier(runway);
            String runwayColor = colorForTier(tier);
            String runwayText = (runway == Integer.MAX_VALUE) ? "Indefinite" : runway + "d [" + tier + "]";
            double goalPct = account.getSavingsGoal().getCompletionPercentage();
            String miniBar = renderProgressBar(goalPct, 8, STATUS_GOOD);

            String row = String.format(
                    "%s%-16s%s %s%-13s%s %s%-13s%s %s %s%5.1f%%%s",
                    ICE_SOFT, truncate(account.getAccountName(), 16), RESET,
                    FROST_WHITE, truncate(String.format("PHP %,.0f", account.getBalance()), 13), RESET,
                    runwayColor, truncate(runwayText, 13), RESET,
                    miniBar,
                    ICE_PRIMARY, goalPct, RESET);
            printBoxRow(row);
        }
        printBoxBottom();
    }

    private void manageAccountsMenu() {
        while (true) {
            clearScreen();
            printBoxTop("ACCOUNT & WALLET MANAGER");
            printMenuOption(1, "Create New Account & Savings Goal");
            printMenuOption(2, "View Account Summary & Transaction Ledger");
            printMenuOption(3, "Update Account / Goal Settings");
            printMenuOption(4, "Delete Account");
            String choice = finishSubmenuAndReadChoice();
            if (choice == null) {
                return;
            }
            switch (choice) {
                case "1" -> runSubScreen(this::createAccount);
                case "2" -> runSubScreen(this::viewAccountDetails);
                case "3" -> runSubScreen(this::updateAccountSettings);
                case "4" -> runSubScreen(this::deleteAccount);
                default -> handleInvalidOption();
            }
        }
    }

    private void createAccount() {
        printSectionHeader("CREATE ACCOUNT & DEDICATED SAVINGS GOAL");
        String name = readNonBlankLine(GLACIER + "Account / Wallet name (e.g., Cash Wallet, GCash): " + RESET);
        if (name == null) {
            return;
        }
        Double initialBalance = readNonNegativeDouble(GLACIER + "Initial balance (PHP): " + RESET);
        if (initialBalance == null) {
            return;
        }
        Double emergencyBuffer = readNonNegativeDouble(GLACIER + "Target emergency buffer (PHP): " + RESET);
        if (emergencyBuffer == null) {
            return;
        }

        System.out.println(CERULEAN_MID + "\n--- Dedicated Savings Goal for " + BOLD + ICE_PRIMARY + name + RESET + CERULEAN_MID + " ---" + RESET);
        String goalName = readNonBlankLine(GLACIER + "Savings goal name: " + RESET);
        if (goalName == null) {
            return;
        }
        Double targetAmount = readPositiveDouble(GLACIER + "Goal target amount (PHP): " + RESET);
        if (targetAmount == null) {
            return;
        }
        LocalDate startDate = readDateOrDefault(GLACIER + "Start date (YYYY-MM-DD, Enter for today): " + RESET, LocalDate.now());
        if (startDate == null) {
            return;
        }
        LocalDate deadlineDate;
        while (true) {
            deadlineDate = readDateOrDefault(
                    GLACIER + "Deadline date (YYYY-MM-DD, Enter for +30 days): " + RESET,
                    startDate.plusDays(30));
            if (deadlineDate == null) {
                return;
            }
            if (!deadlineDate.isBefore(startDate)) {
                break;
            }
            printError("Deadline date cannot be before start date (" + startDate + ").");
        }

        try {
            SavingsGoal goal = new SavingsGoal(goalName, targetAmount, startDate, deadlineDate);
            Account account = new Account(name, initialBalance, emergencyBuffer, goal);
            accounts.add(account);
            analyzer.setTrackedAccounts(accounts);
            saveSilently();
            System.out.println();
            printSuccess("Created account '" + account.getAccountName() + "' (" + account.getAccountId() + ").");
        } catch (IllegalArgumentException ex) {
            printError("Failed to create account: " + ex.getMessage());
        }
    }

    private void viewAccountDetails() {
        printSectionHeader("ACCOUNT SUMMARY & TRANSACTION LEDGER");
        Account account = selectAccount("Select account to inspect");
        if (account == null) {
            return;
        }

        SavingsGoal goal = account.getSavingsGoal();
        double buffer = account.getEmergencyBuffer();
        double bufferPct = (buffer <= 0.0)
                ? (account.getBalance() > 0.0 ? 100.0 : 0.0)
                : Math.min(100.0, (account.getBalance() / buffer) * 100.0);
        String bufferStatus = account.isEmergencyBufferMet()
                ? STATUS_GOOD + "READY" + RESET
                : STATUS_WARN + String.format("SHORTFALL (PHP %,.2f)", account.getEmergencyBufferGap()) + RESET;

        LocalDate estCompletion = goal.estimateCompletionDate();
        String estText = (estCompletion == null) ? TEXT_MUTED + "N/A (No pace yet)" + RESET : FROST_WHITE + estCompletion + RESET;
        int runway = analyzer.calculateRunwayDays(account);

        System.out.println();
        printBoxTop(account.getAccountName() + " (" + account.getAccountId() + ")");
        printBoxRow(String.format("%sCurrent Balance  :%s %sPHP %,.2f%s", GLACIER, RESET, BOLD + FROST_WHITE, account.getBalance(), RESET));
        printBoxRow(String.format("%sEmergency Buffer :%s %sPHP %,.2f%s  [%s]", GLACIER, RESET, ICE_SOFT, buffer, RESET, bufferStatus));
        printBoxRow(GLACIER + "Buffer Readiness : " + RESET
                + renderProgressBar(bufferPct, 20, account.isEmergencyBufferMet() ? STATUS_GOOD : STATUS_WARN)
                + String.format(" %s%5.1f%%%s", ICE_PRIMARY, bufferPct, RESET));
        printBoxRow(GLACIER + "Wallet Fuel      : " + RESET + renderFuelGauge(runway));
        printBoxDivider();
        printBoxRow(String.format("%sSavings Goal     :%s %s%s%s", GLACIER, RESET, BOLD + ICE_PRIMARY, goal.getGoalName(), RESET));
        printBoxRow(GLACIER + "Goal Progress    : " + RESET
                + renderProgressBar(goal.getCompletionPercentage(), 20, STATUS_GOOD)
                + String.format(" %s%5.1f%%%s", ICE_PRIMARY, goal.getCompletionPercentage(), RESET));
        printBoxRow(String.format(
                "%sSaved / Target   :%s %sPHP %,.2f / PHP %,.2f%s %s(Remaining: PHP %,.2f)%s",
                GLACIER, RESET,
                FROST_WHITE, goal.getCurrentSaved(), goal.getTargetAmount(), RESET,
                ICE_SOFT, goal.getRemainingAmount(), RESET));
        printBoxRow(String.format("%sDeadline / Est.  :%s %s%s%s  %s|%s  Est: %s",
                GLACIER, RESET, FROST_WHITE, goal.getDeadlineDate(), RESET, BORDER_INNER, RESET, estText));
        printBoxDivider();

        List<Transaction> ledger = account.getTransactions();
        printBoxRow(BOLD + CERULEAN_MID + "TRANSACTION LEDGER (" + ledger.size() + " recorded)" + RESET);
        if (ledger.isEmpty()) {
            printBoxRow(TEXT_MUTED + "  (No transactions recorded yet.)" + RESET);
        } else {
            for (Transaction tx : ledger) {
                printBoxRow("  " + formatStyledTransaction(tx));
            }
        }
        printBoxBottom();
    }

    private void updateAccountSettings() {
        printSectionHeader("UPDATE ACCOUNT & GOAL SETTINGS");
        Account account = selectAccount("Select account to update");
        if (account == null) {
            return;
        }
        System.out.println(TEXT_MUTED + "Leave blank and press Enter to keep the existing value." + RESET);
        String newName = readLine(GLACIER + "New account name [" + account.getAccountName() + "]: " + RESET);
        if (newName == null) {
            return;
        }
        if (!newName.trim().isEmpty()) {
            account.setAccountName(newName.trim());
        }

        String bufferInput = readLine(GLACIER + String.format("New emergency buffer [%.2f]: ", account.getEmergencyBuffer()) + RESET);
        if (bufferInput == null) {
            return;
        }
        if (!bufferInput.trim().isEmpty()) {
            try {
                account.setEmergencyBuffer(Double.parseDouble(bufferInput.trim()));
            } catch (IllegalArgumentException ex) {
                printError("Invalid emergency buffer: " + ex.getMessage());
                return;
            }
        }

        SavingsGoal goal = account.getSavingsGoal();
        String newGoalName = readLine(GLACIER + "New goal name [" + goal.getGoalName() + "]: " + RESET);
        if (newGoalName == null) {
            return;
        }
        if (!newGoalName.trim().isEmpty()) {
            goal.setGoalName(newGoalName.trim());
        }

        String targetInput = readLine(GLACIER + String.format("New goal target amount [%.2f]: ", goal.getTargetAmount()) + RESET);
        if (targetInput == null) {
            return;
        }
        if (!targetInput.trim().isEmpty()) {
            try {
                goal.setTargetAmount(Double.parseDouble(targetInput.trim()));
            } catch (IllegalArgumentException ex) {
                printError("Invalid target amount: " + ex.getMessage());
                return;
            }
        }

        String deadlineInput = readLine(GLACIER + "New goal deadline [" + goal.getDeadlineDate() + "]: " + RESET);
        if (deadlineInput == null) {
            return;
        }
        if (!deadlineInput.trim().isEmpty()) {
            try {
                goal.setDeadlineDate(LocalDate.parse(deadlineInput.trim()));
            } catch (DateTimeParseException | IllegalArgumentException ex) {
                printError("Invalid deadline date: " + ex.getMessage());
                return;
            }
        }

        saveSilently();
        System.out.println();
        printSuccess("Account settings updated and saved.");
    }

    private void deleteAccount() {
        printSectionHeader("DELETE ACCOUNT");
        Account account = selectAccount("Select account to delete");
        if (account == null) {
            return;
        }
        String confirm = readLine(STATUS_DANGER + "Type YES to permanently delete '" + account.getAccountName() + "': " + RESET);
        if (confirm != null && "YES".equalsIgnoreCase(confirm.trim())) {
            accounts.remove(account);
            analyzer.setTrackedAccounts(accounts);
            saveSilently();
            printSuccess("Account deleted.");
        } else {
            System.out.println(TEXT_MUTED + "Deletion cancelled." + RESET);
        }
    }

    private record TransactionDetails(String description, LocalDate date) {
    }

    private TransactionDetails readTransactionDetails() {
        String description = readNonBlankLine(GLACIER + "Description: " + RESET);
        if (description == null) {
            return null;
        }
        LocalDate date = readDateOrDefault(GLACIER + "Date (YYYY-MM-DD, Enter for today): " + RESET, LocalDate.now());
        if (date == null) {
            return null;
        }
        return new TransactionDetails(description, date);
    }

    private void recordAndDisplayTransaction(Account account, Transaction tx, String balanceLabel, String balanceColor) {
        account.addTransaction(tx);
        analyzer.setTrackedAccounts(accounts);
        saveSilently();
        System.out.println();
        printSuccess("Recorded: " + formatStyledTransaction(tx));
        System.out.printf("     %s%s:%s %sPHP %,.2f%s%n",
                GLACIER, balanceLabel, RESET, BOLD + balanceColor, account.getBalance(), RESET);
    }

    private void logIncomeTransaction() {
        printSectionHeader("LOG INCOME TRANSACTION");
        Account account = selectAccount("Select account to credit income");
        if (account == null) {
            return;
        }
        Double amount = readPositiveDouble(GLACIER + "Income amount (PHP): " + RESET);
        if (amount == null) {
            return;
        }
        String source = readNonBlankLine(GLACIER + "Income source (e.g., Allowance, Freelance): " + RESET);
        if (source == null) {
            return;
        }
        TransactionDetails details = readTransactionDetails();
        if (details == null) {
            return;
        }

        try {
            IncomeTransaction tx = new IncomeTransaction(amount, details.date(), details.description(), source);
            recordAndDisplayTransaction(account, tx, "New Balance", STATUS_GOOD);
        } catch (IllegalArgumentException | ArithmeticException ex) {
            printError("Could not record income: " + ex.getMessage());
        }
    }

    private void logExpenseTransaction() {
        printSectionHeader("LOG EXPENSE TRANSACTION");
        Account account = selectAccount("Select account to debit expense");
        if (account == null) {
            return;
        }
        Double amount = readPositiveDouble(GLACIER + "Expense amount (PHP): " + RESET);
        if (amount == null) {
            return;
        }
        String category = readNonBlankLine(GLACIER + "Category (e.g., Food, Transport, Leisure): " + RESET);
        if (category == null) {
            return;
        }
        String priority = readPriorityTag();
        if (priority == null) {
            return;
        }
        TransactionDetails details = readTransactionDetails();
        if (details == null) {
            return;
        }

        try {
            ExpenseTransaction tx = new ExpenseTransaction(amount, details.date(), details.description(), category, priority);
            recordAndDisplayTransaction(account, tx, "Remaining Balance", FROST_WHITE);
        } catch (IllegalArgumentException | IllegalStateException | ArithmeticException ex) {
            printError("Could not record expense: " + ex.getMessage());
        }
    }

    private void depositToSavingsGoal() {
        printSectionHeader("DEPOSIT TO SAVINGS GOAL");
        Account account = selectAccount("Select account to deposit from");
        if (account == null) {
            return;
        }
        SavingsGoal goal = account.getSavingsGoal();
        System.out.printf("%sAvailable Balance:%s %sPHP %,.2f%s%n",
                GLACIER, RESET, BOLD + FROST_WHITE, account.getBalance(), RESET);
        System.out.println(GLACIER + "Current Goal     : " + RESET
                + renderProgressBar(goal.getCompletionPercentage(), 16, STATUS_GOOD)
                + String.format(" %s%.1f%%%s %s(%s)%s",
                ICE_PRIMARY, goal.getCompletionPercentage(), RESET, ICE_SOFT, goal.getGoalName(), RESET));
        Double amount = readPositiveDouble(GLACIER + "Amount to deposit to goal (PHP): " + RESET);
        if (amount == null) {
            return;
        }
        try {
            account.depositToGoal(amount);
            analyzer.setTrackedAccounts(accounts);
            saveSilently();
            System.out.println();
            printSuccess("Deposited PHP " + String.format("%,.2f", amount) + " to '" + goal.getGoalName() + "'.");
            System.out.println("     " + GLACIER + "Updated Progress: " + RESET
                    + renderProgressBar(goal.getCompletionPercentage(), 20, STATUS_GOOD)
                    + String.format(" %s%5.1f%%%s %s(PHP %,.2f / PHP %,.2f)%s",
                    ICE_PRIMARY, goal.getCompletionPercentage(), RESET,
                    ICE_SOFT, goal.getCurrentSaved(), goal.getTargetAmount(), RESET));
        } catch (IllegalArgumentException | IllegalStateException | ArithmeticException ex) {
            printError("Deposit failed: " + ex.getMessage());
        }
    }

    private void runNeedWantAnalyzerMenu() {
        while (true) {
            clearScreen();
            printBoxTop("NEED vs. WANT RATIO ANALYZER");
            printMenuOption(1, "Analyze Single Account");
            printMenuOption(2, "Analyze All Accounts Combined");
            printBoxRow(String.format(
                    "  %s[3]%s %sCustomize Target Ratios%s %s(Current: %.0f/%.0f/%.0f)%s",
                    BOLD + CERULEAN_LIGHT, RESET,
                    FROST_WHITE, RESET,
                    TEXT_MUTED,
                    analyzer.getTargetNeedRatio(),
                    analyzer.getTargetWantRatio(),
                    analyzer.getTargetSavingsRatio(),
                    RESET));
            String choice = finishSubmenuAndReadChoice();
            if (choice == null) {
                return;
            }
            switch (choice) {
                case "1" -> runSubScreen(() -> {
                    Account account = selectAccount("Select account to analyze");
                    if (account != null) {
                        Map<String, Double> ratio = analyzer.calculateNeedWantRatio(account);
                        printRatioAnalysis("Account: " + account.getAccountName(), ratio);
                    }
                });
                case "2" -> runSubScreen(() -> {
                    if (accounts.isEmpty()) {
                        printError("No accounts available.");
                    } else {
                        Map<String, Double> ratio = analyzer.calculateNeedWantRatio(accounts);
                        printRatioAnalysis("All Accounts Combined (" + accounts.size() + ")", ratio);
                    }
                });
                case "3" -> runSubScreen(this::configureTargetRatios);
                default -> handleInvalidOption();
            }
        }
    }

    private void printRatioAnalysis(String scopeTitle, Map<String, Double> ratio) {
        double need = ratio.get(ExpenseTransaction.PRIORITY_NEED);
        double want = ratio.get(ExpenseTransaction.PRIORITY_WANT);
        double savings = ratio.get(ExpenseTransaction.PRIORITY_SAVINGS);
        boolean wantOver = analyzer.isWantSpendingOverTarget(ratio);

        System.out.println();
        printBoxTop("RATIO ANALYSIS : " + scopeTitle);
        printBoxRow(String.format(
                "%-8s %s  %s%5.1f%%%s  %s(Target: %5.1f%%)%s",
                BOLD + CERULEAN_LIGHT + "NEED" + RESET,
                renderProgressBar(need, 20, CERULEAN_LIGHT),
                FROST_WHITE, need, RESET,
                TEXT_MUTED, analyzer.getTargetNeedRatio(), RESET));
        printBoxRow(String.format(
                "%-8s %s  %s%5.1f%%%s  %s(Target: %5.1f%%)%s",
                BOLD + (wantOver ? STATUS_DANGER : STATUS_WARN) + "WANT" + RESET,
                renderProgressBar(want, 20, wantOver ? STATUS_DANGER : STATUS_WARN),
                FROST_WHITE, want, RESET,
                TEXT_MUTED, analyzer.getTargetWantRatio(), RESET));
        printBoxRow(String.format(
                "%-8s %s  %s%5.1f%%%s  %s(Target: %5.1f%%)%s",
                BOLD + STATUS_GOOD + "SAVINGS" + RESET,
                renderProgressBar(savings, 20, STATUS_GOOD),
                FROST_WHITE, savings, RESET,
                TEXT_MUTED, analyzer.getTargetSavingsRatio(), RESET));
        printBoxDivider();
        if (need + want + savings == 0.0) {
            printBoxRow(TEXT_MUTED + "No expense transactions recorded yet." + RESET);
        } else if (wantOver) {
            printBoxRow(STATUS_DANGER + String.format("[ALERT] WANT spending exceeds your %.1f%% target!", analyzer.getTargetWantRatio()) + RESET);
        } else {
            printBoxRow(STATUS_GOOD + "[OK] Discretionary WANT spending is within your target." + RESET);
        }
        printBoxBottom();
    }

    private void configureTargetRatios() {
        printSectionHeader("CUSTOMIZE TARGET RATIOS (MUST SUM TO 100%)");
        Double need = readNonNegativeDouble(GLACIER + "Target NEED % (e.g., 50): " + RESET);
        if (need == null) {
            return;
        }
        Double want = readNonNegativeDouble(GLACIER + "Target WANT % (e.g., 30): " + RESET);
        if (want == null) {
            return;
        }
        Double savings = readNonNegativeDouble(GLACIER + "Target SAVINGS % (e.g., 20): " + RESET);
        if (savings == null) {
            return;
        }
        try {
            analyzer.setTargetRatios(need, want, savings);
            System.out.println();
            printSuccess(String.format("Updated target ratios to %.1f%% / %.1f%% / %.1f%%.", need, want, savings));
        } catch (IllegalArgumentException ex) {
            printError(ex.getMessage());
        }
    }

    private void runRunwayCountdownMenu() {
        while (true) {
            clearScreen();
            printBoxTop("ALLOWANCE RUNWAY (WALLET FUEL GAUGE)");
            printMenuOption(1, "Auto-Calculate from Account Spending History");
            printMenuOption(2, "Manual Runway Calculator (Custom Balance & Rate)");
            String choice = finishSubmenuAndReadChoice();
            if (choice == null) {
                return;
            }
            switch (choice) {
                case "1" -> runSubScreen(() -> {
                    Account account = selectAccount("Select account for runway countdown");
                    if (account != null) {
                        double dailyBurn = analyzer.calculateDailyBurnRate(account);
                        int days = analyzer.calculateRunwayDays(account);
                        printFuelGaugeCard(account.getAccountName(), account.getBalance(), dailyBurn, days);
                    }
                });
                case "2" -> {
                    clearScreen();
                    printSectionHeader("MANUAL RUNWAY CALCULATOR");
                    Double balance = readNonNegativeDouble(GLACIER + "Current balance B (PHP): " + RESET);
                    if (balance == null) {
                        return;
                    }
                    Double spendingRate = readNonNegativeDouble(GLACIER + "Spending rate S (PHP): " + RESET);
                    if (spendingRate == null) {
                        return;
                    }
                    Integer periodUnit = readPeriodUnit();
                    if (periodUnit == null) {
                        return;
                    }
                    int days = analyzer.calculateRunwayDays(balance, spendingRate, periodUnit);
                    double dailyBurn = spendingRate / periodUnit;
                    printFuelGaugeCard("Manual Projection", balance, dailyBurn, days);
                    pauseForEnter();
                }
                default -> handleInvalidOption();
            }
        }
    }

    private void printFuelGaugeCard(String title, double balance, double dailyBurn, int days) {
        System.out.println();
        printBoxTop("WALLET FUEL GAUGE : " + title);
        printBoxRow(GLACIER + "Fuel Level      : " + RESET + renderFuelGauge(days));
        printBoxRow(String.format("%sCurrent Balance :%s %sPHP %,.2f%s", GLACIER, RESET, BOLD + FROST_WHITE, balance, RESET));
        printBoxRow(String.format("%sDaily Burn Rate :%s %sPHP %,.2f / day%s", GLACIER, RESET, ICE_SOFT, dailyBurn, RESET));
        printBoxRow(GLACIER + "Projection      : " + RESET + colorizeReportLine(analyzer.formatRunwaySummary(days)));
        printBoxBottom();
    }

    private void runPurchaseSimulatorFlow() {
        printSectionHeader("SHOULD I BUY THIS? PURCHASE SIMULATOR");
        Account account = selectAccount("Select account to simulate purchase against");
        if (account == null) {
            return;
        }
        Double cost = readPositiveDouble(GLACIER + "Planned purchase cost (PHP): " + RESET);
        if (cost == null) {
            return;
        }
        String category = readNonBlankLine(GLACIER + "Purchase category (e.g., Gadgets, Food): " + RESET);
        if (category == null) {
            return;
        }
        String priority = readPriorityTag();
        if (priority == null) {
            return;
        }
        String description = readNonBlankLine(GLACIER + "Item description: " + RESET);
        if (description == null) {
            return;
        }

        String simulationReport = simulator.simulateImpact(account, cost, priority);
        System.out.println();
        System.out.println(colorizeReport(simulationReport));

        if (cost > account.getBalance()) {
            printError("Purchase cannot be recorded because funds are insufficient.");
            return;
        }

        String confirm = readLine(STATUS_WARN + "Confirm and record this as a real expense? (y/N): " + RESET);
        if (confirm != null && ("y".equalsIgnoreCase(confirm.trim()) || "yes".equalsIgnoreCase(confirm.trim()))) {
            try {
                ExpenseTransaction tx = new ExpenseTransaction(
                        cost,
                        LocalDate.now(),
                        description,
                        category,
                        priority);
                account.addTransaction(tx);
                analyzer.setTrackedAccounts(accounts);
                saveSilently();
                printSuccess("Purchase recorded: " + formatStyledTransaction(tx));
            } catch (IllegalArgumentException | IllegalStateException | ArithmeticException ex) {
                printError("Failed to record purchase: " + ex.getMessage());
            }
        } else {
            System.out.println(TEXT_MUTED + "Simulation discarded. Account balances and goals were NOT modified." + RESET);
        }
    }

    private void generatePolymorphicReports() {
        analyzer.setTrackedAccounts(accounts);
        List<FinancialReportable> reports = Arrays.asList(analyzer, simulator);
        for (FinancialReportable reportSource : reports) {
            System.out.println(colorizeReport(reportSource.generateReport()));
            System.out.println();
        }
    }

    private void runSubScreen(Runnable action) {
        clearScreen();
        action.run();
        pauseForEnter();
    }

    private void handleInvalidOption() {
        System.out.println();
        printError("Invalid option.");
        pauseForEnter();
    }

    private String finishSubmenuAndReadChoice() {
        printBoxDivider();
        printBoxRow("  " + TEXT_MUTED + "[0]" + RESET + " " + ICE_SOFT + "Back to Main Menu" + RESET);
        printBoxBottom();
        String choice = readLine(CERULEAN_LIGHT + "> " + RESET + BOLD + ICE_PRIMARY + "Select option: " + RESET);
        if (choice == null || "0".equals(choice.trim())) {
            return null;
        }
        return choice.trim();
    }

    private static void printMenuOption(int number, String label) {
        printBoxRow("  " + BOLD + CERULEAN_LIGHT + "[" + number + "]" + RESET + " " + FROST_WHITE + label + RESET);
    }

    private Account selectAccount(String promptTitle) {
        if (accounts.isEmpty()) {
            printError("No accounts available. Create one first under [2] Manage Accounts.");
            return null;
        }
        System.out.println(BOLD + ICE_PRIMARY + promptTitle + ":" + RESET);
        for (int i = 0; i < accounts.size(); i++) {
            Account a = accounts.get(i);
            System.out.printf("  %s[%d]%s %s%s%s %s(%s)%s - Balance: %sPHP %,.2f%s%n",
                    BOLD + CERULEAN_LIGHT, i + 1, RESET,
                    FROST_WHITE, a.getAccountName(), RESET,
                    TEXT_MUTED, a.getAccountId(), RESET,
                    ICE_PRIMARY, a.getBalance(), RESET);
        }
        System.out.println("  " + TEXT_MUTED + "[0] Cancel" + RESET);
        while (true) {
            String input = readLine(CERULEAN_LIGHT + "> " + RESET + GLACIER + "Choose account number: " + RESET);
            if (input == null || "0".equals(input.trim())) {
                return null;
            }
            try {
                int index = Integer.parseInt(input.trim());
                if (index >= 1 && index <= accounts.size()) {
                    return accounts.get(index - 1);
                }
            } catch (NumberFormatException ignored) {
            }
            printError("Enter a number between 0 and " + accounts.size() + ".");
        }
    }

    private BigDecimal calculateTotalBalance() {
        BigDecimal total = BigDecimal.ZERO;
        for (Account account : accounts) {
            total = total.add(BigDecimal.valueOf(account.getBalance()));
        }
        return total;
    }

    private void saveSilently() {
        try {
            storageManager.saveData(accounts);
        } catch (RuntimeException ex) {
            System.out.println(STATUS_DANGER + "[ERROR]" + RESET + " " + ICE_SOFT + "Failed to save data: " + ex.getMessage() + RESET);
        }
    }

    private String readLine(String prompt) {
        System.out.print(prompt);
        if (!scanner.hasNextLine()) {
            return null;
        }
        return scanner.nextLine();
    }

    private String readNonBlankLine(String prompt) {
        while (true) {
            String line = readLine(prompt);
            if (line == null) {
                return null;
            }
            if (!line.trim().isEmpty()) {
                return line.trim();
            }
            printError("Input cannot be empty.");
        }
    }

    private Double readPositiveDouble(String prompt) {
        while (true) {
            String line = readLine(prompt);
            if (line == null) {
                return null;
            }
            try {
                double value = Double.parseDouble(line.trim());
                if (Double.isFinite(value) && value > 0.0) {
                    return value;
                }
            } catch (NumberFormatException ignored) {
            }
            printError("Please enter a valid positive number.");
        }
    }

    private Double readNonNegativeDouble(String prompt) {
        while (true) {
            String line = readLine(prompt);
            if (line == null) {
                return null;
            }
            try {
                double value = Double.parseDouble(line.trim());
                if (Double.isFinite(value) && value >= 0.0) {
                    return value;
                }
            } catch (NumberFormatException ignored) {
            }
            printError("Please enter a valid non-negative number (0 or greater).");
        }
    }

    private LocalDate readDateOrDefault(String prompt, LocalDate defaultDate) {
        while (true) {
            String line = readLine(prompt);
            if (line == null) {
                return null;
            }
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                return defaultDate;
            }
            try {
                return LocalDate.parse(trimmed);
            } catch (DateTimeParseException ex) {
                printError("Invalid date format. Use YYYY-MM-DD (e.g., " + LocalDate.now() + ").");
            }
        }
    }

    private String readPriorityTag() {
        while (true) {
            String line = readLine(GLACIER + "Priority tag (" + RESET
                    + CERULEAN_LIGHT + "NEED" + RESET + GLACIER + " / " + RESET
                    + STATUS_WARN + "WANT" + RESET + GLACIER + " / " + RESET
                    + STATUS_GOOD + "SAVINGS" + RESET + GLACIER + "): " + RESET);
            if (line == null) {
                return null;
            }
            String normalized = line.trim().toUpperCase(Locale.ROOT);
            if (ExpenseTransaction.PRIORITY_NEED.equals(normalized)
                    || ExpenseTransaction.PRIORITY_WANT.equals(normalized)
                    || ExpenseTransaction.PRIORITY_SAVINGS.equals(normalized)) {
                return normalized;
            }
            printError("Invalid priority tag. Enter NEED, WANT, or SAVINGS.");
        }
    }

    private Integer readPeriodUnit() {
        while (true) {
            String line = readLine(GLACIER + "Period unit (1 = Daily, 7 = Weekly): " + RESET);
            if (line == null) {
                return null;
            }
            String trimmed = line.trim();
            if ("1".equals(trimmed)) {
                return 1;
            }
            if ("7".equals(trimmed)) {
                return 7;
            }
            printError("Enter 1 for daily or 7 for weekly.");
        }
    }

    private static void printSectionHeader(String title) {
        String clipped = truncate(title, BOX_WIDTH - 6);
        String bar = "─".repeat(Math.max(2, BOX_WIDTH - clipped.length() - 5));
        System.out.println(BORDER_OUTER + "╭─ " + BOLD + ICE_PRIMARY + clipped + RESET + BORDER_OUTER + " " + bar + "╮" + RESET);
        System.out.println(BORDER_OUTER + "╰" + "─".repeat(BOX_WIDTH - 2) + "╯" + RESET);
    }

    private static void printBoxTopPlain() {
        System.out.println(BORDER_OUTER + "╭" + "─".repeat(BOX_WIDTH - 2) + "╮" + RESET);
    }

    private static void printBoxTop(String title) {
        String clipped = truncate(title, BOX_WIDTH - 6);
        int trailingDashes = Math.max(1, BOX_WIDTH - clipped.length() - 5);
        System.out.println(BORDER_OUTER + "╭─ " + BOLD + ICE_PRIMARY + clipped + RESET + BORDER_OUTER + " " + "─".repeat(trailingDashes) + "╮" + RESET);
    }

    private static void printBoxDivider() {
        System.out.println(BORDER_OUTER + "├" + BORDER_INNER + "─".repeat(BOX_WIDTH - 2) + BORDER_OUTER + "┤" + RESET);
    }

    private static void printBoxRow(String content) {
        System.out.println(BORDER_OUTER + "│ " + RESET + padRightVisible(content) + BORDER_OUTER + " │" + RESET);
    }

    private static void printBoxCenteredRow(String content) {
        System.out.println(BORDER_OUTER + "│ " + RESET + centerVisible(content) + BORDER_OUTER + " │" + RESET);
    }

    private static void printBoxBottom() {
        System.out.println(BORDER_OUTER + "╰" + "─".repeat(BOX_WIDTH - 2) + "╯" + RESET);
    }

    private static int visibleLength(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        return ANSI_PATTERN.matcher(text).replaceAll("").length();
    }

    private static String padRightVisible(String text) {
        String safe = (text == null) ? "" : text;
        int visible = visibleLength(safe);
        if (visible <= INNER_WIDTH) {
            return safe + " ".repeat(INNER_WIDTH - visible);
        }
        return truncateVisible(safe);
    }

    private static String centerVisible(String text) {
        String safe = (text == null) ? "" : text;
        int visible = visibleLength(safe);
        if (visible >= INNER_WIDTH) {
            return truncateVisible(safe);
        }
        int leftPad = (INNER_WIDTH - visible) / 2;
        int rightPad = INNER_WIDTH - visible - leftPad;
        return " ".repeat(leftPad) + safe + " ".repeat(rightPad);
    }

    private static String truncateVisible(String text) {
        if (INNER_WIDTH <= 3) {
            return ".".repeat(Math.max(0, INNER_WIDTH));
        }
        StringBuilder out = new StringBuilder();
        Matcher matcher = ANSI_PATTERN.matcher(text);
        int visibleCount = 0;
        int limit = INNER_WIDTH - 3;
        int index = 0;

        while (index < text.length() && visibleCount < limit) {
            if (matcher.find(index) && matcher.start() == index) {
                out.append(matcher.group());
                index = matcher.end();
            } else {
                out.append(text.charAt(index));
                visibleCount++;
                index++;
            }
        }
        out.append("...").append(RESET);
        int finalVisible = visibleCount + 3;
        String result = out.toString();
        return (finalVisible < INNER_WIDTH) ? result + " ".repeat(INNER_WIDTH - finalVisible) : result;
    }

    private static String renderProgressBar(double percent, int width, String fillColor) {
        double clamped = (percent < 0.0) ? 0.0 : (Math.min(percent, 100.0));
        int filled = (int) Math.round((clamped / 100.0) * width);
        int empty = Math.max(0, width - filled);
        return BORDER_INNER + "[" + fillColor + "█".repeat(filled) + BORDER_INNER + "░".repeat(empty) + "]" + RESET;
    }

    private String renderHealthMeter(int score) {
        String color = (score >= 75) ? STATUS_GOOD : (score >= 45 ? STATUS_WARN : STATUS_DANGER);
        String bar = renderProgressBar(score, 16, color);
        return String.format("%s %s%d/100 (%s)%s", bar, BOLD + color, score, analyzer.getHealthRating(score), RESET);
    }

    private String renderFuelGauge(int runwayDays) {
        String tier = analyzer.getRunwayWarningTier(runwayDays);
        String color = colorForTier(tier);
        double pct;
        if (runwayDays <= 0) {
            pct = 0.0;
        } else if (runwayDays >= 14) {
            pct = 100.0;
        } else {
            pct = (runwayDays / 14.0) * 100.0;
        }
        String bar = renderProgressBar(pct, 16, color);
        String label = (runwayDays == Integer.MAX_VALUE)
                ? "INDEFINITE"
                : runwayDays + "d [" + tier + "]";
        return TEXT_MUTED + "E " + RESET + bar + TEXT_MUTED + " F  " + RESET + BOLD + color + label + RESET;
    }

    private static String colorForTier(String tier) {
        return switch (tier) {
            case "SAFE", "INDEFINITE" -> STATUS_GOOD;
            case "LOW_RUNWAY" -> STATUS_WARN;
            default -> STATUS_DANGER;
        };
    }

    private static String formatStyledTransaction(Transaction tx) {
        if (tx instanceof IncomeTransaction income) {
            return String.format("%s[%s]%s %s+PHP %,.2f%s %s%s (%s)%s",
                    TEXT_MUTED, income.getDate(), RESET,
                    STATUS_GOOD, income.getAmount(), RESET,
                    ICE_SOFT, income.getDescription(), income.getSource(), RESET);
        }
        if (tx instanceof ExpenseTransaction expense) {
            String badge = formatPriorityBadge(expense.getPriorityTag());
            return String.format("%s[%s]%s %s-PHP %,.2f%s %s%s%s %s",
                    TEXT_MUTED, expense.getDate(), RESET,
                    STATUS_DANGER, expense.getAmount(), RESET,
                    ICE_SOFT, expense.getDescription(), RESET, badge);
        }
        return tx.getSummary();
    }

    private static String formatPriorityBadge(String priority) {
        return switch (priority) {
            case ExpenseTransaction.PRIORITY_NEED -> CERULEAN_LIGHT + "[NEED]" + RESET;
            case ExpenseTransaction.PRIORITY_WANT -> STATUS_WARN + "[WANT]" + RESET;
            case ExpenseTransaction.PRIORITY_SAVINGS -> STATUS_GOOD + "[SAVINGS]" + RESET;
            default -> "[" + priority + "]";
        };
    }

    private static String colorizeReport(String plainReport) {
        String[] lines = plainReport.split("\\R");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            sb.append(colorizeReportLine(lines[i]));
            if (i < lines.length - 1) {
                sb.append('\n');
            }
        }
        return sb.toString();
    }

    private static String colorizeReportLine(String line) {
        String trimmed = line.trim();
        if (trimmed.startsWith("===") || trimmed.startsWith("---")) {
            return BORDER_OUTER + line + RESET;
        }
        if (trimmed.startsWith("CENTSENSE ") || trimmed.startsWith("PURCHASE ")) {
            return BOLD + ICE_PRIMARY + line + RESET;
        }
        if (line.contains("Not Recommended")
                || line.contains("INSUFFICIENT FUNDS")
                || line.contains("[CRITICAL]")
                || line.contains("[ALERT]")
                || line.contains("(At Risk)")) {
            return STATUS_DANGER + line + RESET;
        }
        if (line.contains("Proceed with Caution")
                || line.contains("[LOW_RUNWAY]")
                || line.contains("(Moderate)")
                || line.contains("Shortfall")) {
            return STATUS_WARN + line + RESET;
        }
        if (line.contains("Safe to Buy")
                || line.contains("[SAFE]")
                || line.contains("(Healthy)")
                || line.contains("READY")) {
            return STATUS_GOOD + line + RESET;
        }
        return ICE_SOFT + line + RESET;
    }

    private static void printSuccess(String message) {
        System.out.println(BOLD + STATUS_GOOD + "[OK]" + RESET + " " + FROST_WHITE + message + RESET);
    }

    private static void printError(String message) {
        System.out.println(BOLD + STATUS_DANGER + "[!]" + RESET + " " + ICE_SOFT + message + RESET);
    }

    private void clearScreen() {
        if (System.console() != null) {
            System.out.print("\033[H\033[2J\033[3J");
            System.out.flush();
        } else {
            System.out.println();
        }
    }

    private void pauseForEnter() {
        System.out.print(TEXT_MUTED + "\nPress Enter to continue..." + RESET);
        if (scanner.hasNextLine()) {
            scanner.nextLine();
        }
    }

    private static String truncate(String text, int maxLen) {
        if (text == null) {
            return "";
        }
        if (text.length() <= maxLen) {
            return text;
        }
        return text.substring(0, maxLen - 3) + "...";
    }
}
