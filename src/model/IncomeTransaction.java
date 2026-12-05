package model;

import java.time.LocalDate;

public class IncomeTransaction extends Transaction
{
    private final String source;

    public IncomeTransaction(String transactionId, double amount, LocalDate date, String description, String source)
    {
        super(transactionId, amount, date, description);
        this.source = SavingsGoal.requireNonBlank(source, "Income source");
    }

    public IncomeTransaction(double amount, LocalDate date, String description, String source) {this(generateId("INC"), amount, date, description, source);}

    @Override
    public void applyToAccount(Account account)
    {
        if (account == null) throw new IllegalArgumentException("Target account cannot be null.");
        account.credit(getAmount());
    }

    public String getSource() {
        return source;
    }

    @Override
    public String getSummary()
    {
        return String.format("[%s] %-12s | INCOME  | +PHP %,.2f | %s (Source: %s)", getDate(), getTransactionId(), getAmount(), getDescription(), source);
    }
}
