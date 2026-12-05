package model;

import java.time.LocalDate;
import java.util.Locale;

public class ExpenseTransaction extends Transaction
{

    public static final String PRIORITY_NEED = "NEED";
    public static final String PRIORITY_WANT = "WANT";
    public static final String PRIORITY_SAVINGS = "SAVINGS";

    private final String category;
    private final String priorityTag;

    public ExpenseTransaction(String transactionId, double amount, LocalDate date, String description, String category, String priorityTag)
    {
        super(transactionId, amount, date, description);
        this.category = SavingsGoal.requireNonBlank(category, "Category");
        this.priorityTag = normalizeAndValidatePriority(priorityTag);
    }

    public ExpenseTransaction(double amount, LocalDate date, String description, String category, String priorityTag)
    {
        this(generateId("EXP"), amount, date, description, category, priorityTag);
    }

    private static String normalizeAndValidatePriority(String priorityTag)
    {
        String normalized = SavingsGoal.requireNonBlank(priorityTag, "Priority tag").toUpperCase(Locale.ROOT);
        if (!PRIORITY_NEED.equals(normalized)
                && !PRIORITY_WANT.equals(normalized)
                && !PRIORITY_SAVINGS.equals(normalized))
        {
            throw new IllegalArgumentException("Invalid priority tag: '" + priorityTag + "'. Allowed values are NEED, WANT, or SAVINGS.");
        }
        return normalized;
    }

    @Override
    public void applyToAccount(Account account)
    {
        if (account == null) throw new IllegalArgumentException("Target account cannot be null.");
        account.debit(getAmount());
    }

    public String getPriorityTag() {
        return priorityTag;
    }

    public String getCategory() {
        return category;
    }

    @Override
    public String getSummary()
    {
        return String.format("[%s] %-12s | EXPENSE | -PHP %,.2f | %s [%s | %s]", getDate(), getTransactionId(), getAmount(), getDescription(), category, priorityTag);
    }
}
