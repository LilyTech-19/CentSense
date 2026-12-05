package model;

import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;

public abstract class Transaction
{

    private final String transactionId;
    private final double amount;
    private final LocalDate date;
    private final String description;

    protected Transaction(String transactionId, double amount, LocalDate date, String description)
    {
        this.transactionId = SavingsGoal.requireNonBlank(transactionId, "Transaction ID");
        this.amount = SavingsGoal.requirePositiveFinite(amount, "Transaction amount");
        if (date == null) throw new IllegalArgumentException("Transaction date cannot be null.");

        this.date = date;
        this.description = SavingsGoal.requireNonBlank(description, "Description");
    }

    protected Transaction(double amount, LocalDate date, String description)
    {
        this(generateId("TXN"), amount, date, description);
    }

    protected static String generateId(String prefix)
    {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }

    public abstract void applyToAccount(Account account);

    public String getSummary()
    {
        return String.format("[%s] %-12s | PHP %,.2f | %s", date, transactionId, amount, description);
    }

    public String getTransactionId() {
        return transactionId;
    }

    public double getAmount() {
        return amount;
    }

    public LocalDate getDate() {
        return date;
    }

    public String getDescription() {
        return description;
    }

    @Override
    public String toString() {
        return getSummary();
    }
}
