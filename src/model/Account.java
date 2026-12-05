package model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class Account
{
    private final String accountId;
    private String accountName;
    private double balance;
    private double emergencyBuffer;
    private SavingsGoal savingsGoal;
    private List<Transaction> transactions;

    public Account(String accountId, String accountName, double initialBalance, double emergencyBuffer, SavingsGoal savingsGoal) {
        this.accountId = SavingsGoal.requireNonBlank(accountId, "Account ID");
        this.accountName = SavingsGoal.requireNonBlank(accountName, "Account name");
        this.balance = SavingsGoal.requireNonNegativeFinite(initialBalance, "Initial balance");
        this.emergencyBuffer = SavingsGoal.requireNonNegativeFinite(emergencyBuffer, "Emergency buffer");

        if (savingsGoal == null) throw new IllegalArgumentException("Savings goal cannot be null.");

        this.savingsGoal = savingsGoal;
        this.transactions = new ArrayList<>();
    }

    public Account(String accountName, double initialBalance, double emergencyBuffer, SavingsGoal savingsGoal)
    {
        this("ACC-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT), accountName, initialBalance, emergencyBuffer, savingsGoal);
    }

    private Account(String accountId, String accountName, double balance, double emergencyBuffer, SavingsGoal savingsGoal, List<Transaction> transactions)
    {
        this.accountId = accountId;
        this.accountName = accountName;
        this.balance = balance;
        this.emergencyBuffer = emergencyBuffer;
        this.savingsGoal = savingsGoal;
        this.transactions = transactions;
    }

    public static Account restore(String accountId, String accountName, double balance, double emergencyBuffer, SavingsGoal savingsGoal, List<Transaction> transactions)
    {
        String validId = SavingsGoal.requireNonBlank(accountId, "Account ID");
        String validName = SavingsGoal.requireNonBlank(accountName, "Account name");
        double validBalance = SavingsGoal.requireNonNegativeFinite(balance, "Balance");
        double validBuffer = SavingsGoal.requireNonNegativeFinite(emergencyBuffer, "Emergency buffer");

        if (savingsGoal == null) throw new IllegalArgumentException("Savings goal cannot be null.");

        List<Transaction> restoredTransactions = new ArrayList<>();
        if (transactions != null) {
            for (Transaction tx : transactions) {
                if (tx == null) throw new IllegalArgumentException("Transaction list cannot contain null entries.");

                for (Transaction existing : restoredTransactions) {
                    if (existing.getTransactionId().equals(tx.getTransactionId())) throw new IllegalArgumentException("Duplicate transaction ID: " + tx.getTransactionId());
                }
                restoredTransactions.add(tx);
            }
        }
        return new Account(validId, validName, validBalance, validBuffer, savingsGoal, restoredTransactions);
    }

    void credit(double amount)
    {
        double validAmount = SavingsGoal.requirePositiveFinite(amount, "Credit amount");
        this.balance = SavingsGoal.exactAdd(this.balance, validAmount);
    }

    void debit(double amount)
    {
        double validAmount = SavingsGoal.requirePositiveFinite(amount, "Debit amount");
        if (validAmount > this.balance) throw new IllegalStateException(String.format("Insufficient funds in '%s': attempted PHP %,.2f, available PHP %,.2f.", accountName, validAmount, balance));
        this.balance = SavingsGoal.exactSubtract(this.balance, validAmount);
    }

    public void addTransaction(Transaction t)
    {
        if (t == null) throw new IllegalArgumentException("Transaction cannot be null.");
        if (this.transactions == null) this.transactions = new ArrayList<>();

        for (Transaction existing : this.transactions)
        {
            if (existing.getTransactionId().equals(t.getTransactionId())) throw new IllegalArgumentException("Duplicate transaction ID: " + t.getTransactionId());
        }

        t.applyToAccount(this);
        this.transactions.add(t);
    }

    public void depositToGoal(double amount)
    {
        SavingsGoal goal = requireConfiguredGoal();
        double validAmount = SavingsGoal.requirePositiveFinite(amount, "Goal deposit amount");

        if (validAmount > this.balance) throw new IllegalStateException(String.format("Insufficient funds to deposit PHP %,.2f to goal (available: PHP %,.2f).", validAmount, balance));

        Transaction savingsTx = new ExpenseTransaction(validAmount, LocalDate.now(), "Deposit to savings goal: " + goal.getGoalName(), "Savings Goal", ExpenseTransaction.PRIORITY_SAVINGS);
        addTransaction(savingsTx);
        goal.addFunds(validAmount);
    }

    public double getBalance() {return balance;}

    public List<Transaction> getTransactions()
    {
        if (transactions == null) return Collections.emptyList();
        return Collections.unmodifiableList(transactions);
    }

    public void displaySummary()
    {
        SavingsGoal goal = requireConfiguredGoal();
        String bufferStatus = isEmergencyBufferMet()
                ? "READY (Buffer met)"
                : String.format("SHORTFALL (PHP %,.2f needed)", getEmergencyBufferGap());
        LocalDate estCompletion = goal.estimateCompletionDate();
        String estText = (estCompletion == null) ? "N/A (No pace yet)" : estCompletion.toString();
        int txCount = (transactions == null) ? 0 : transactions.size();

        System.out.println("============================================================");
        System.out.printf(" ACCOUNT SUMMARY : %s (%s)%n", accountName, accountId);
        System.out.println("------------------------------------------------------------");
        System.out.printf(" Current Balance  : PHP %,.2f%n", balance);
        System.out.printf(" Emergency Buffer : PHP %,.2f [%s]%n", emergencyBuffer, bufferStatus);
        System.out.printf(" Transactions     : %d recorded%n", txCount);
        System.out.println("------------------------------------------------------------");
        System.out.printf(" Savings Goal     : %s%n", goal.getGoalName());
        System.out.printf(
                " Goal Progress    : PHP %,.2f / PHP %,.2f (%.1f%%)%n",
                goal.getCurrentSaved(),
                goal.getTargetAmount(),
                goal.getCompletionPercentage());
        System.out.printf(" Remaining Goal   : PHP %,.2f%n", goal.getRemainingAmount());
        System.out.printf(" Goal Deadline    : %s | Est. Completion: %s%n", goal.getDeadlineDate(), estText);
        System.out.println("============================================================");
    }

    public String getAccountId() {return accountId;}
    public String getAccountName() {return accountName;}
    public void setAccountName(String accountName) {this.accountName = SavingsGoal.requireNonBlank(accountName, "Account name");}
    public double getEmergencyBuffer() {return emergencyBuffer;}
    public void setEmergencyBuffer(double emergencyBuffer) {this.emergencyBuffer = SavingsGoal.requireNonNegativeFinite(emergencyBuffer, "Emergency buffer");}
    public SavingsGoal getSavingsGoal() {return savingsGoal;}
    public void setSavingsGoal(SavingsGoal savingsGoal) {
        if (savingsGoal == null) throw new IllegalArgumentException("Savings goal cannot be null.");
        this.savingsGoal = savingsGoal;
    }
    public double getEmergencyBufferGap() {return Math.max(0.0, SavingsGoal.exactSubtract(emergencyBuffer, balance));}
    public boolean isEmergencyBufferMet() {return balance >= emergencyBuffer;}

    public Account deepCopy()
    {
        SavingsGoal goal = requireConfiguredGoal();
        List<Transaction> copiedTransactions = (this.transactions == null)
                ? new ArrayList<>()
                : new ArrayList<>(this.transactions);
        return new Account(
                this.accountId,
                this.accountName,
                this.balance,
                this.emergencyBuffer,
                goal.copy(), copiedTransactions);
    }

    private SavingsGoal requireConfiguredGoal()
    {
        if (this.savingsGoal == null) throw new IllegalStateException("Account has no savings goal configured.");
        return this.savingsGoal;
    }
}
