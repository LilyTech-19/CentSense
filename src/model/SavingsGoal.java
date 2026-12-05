package model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

public class SavingsGoal
{
    private String goalName;
    private double targetAmount;
    private double currentSaved;
    private final LocalDate startDate;
    private LocalDate deadlineDate;

    public SavingsGoal(String goalName, double targetAmount, LocalDate startDate, LocalDate deadlineDate)
    {
        this(goalName, targetAmount, 0.0, startDate, deadlineDate);
    }

    public SavingsGoal(String goalName, double targetAmount, double currentSaved, LocalDate startDate, LocalDate deadlineDate)
    {
        this.goalName = requireNonBlank(goalName, "Goal name");
        this.targetAmount = requirePositiveFinite(targetAmount, "Target amount");
        this.currentSaved = requireNonNegativeFinite(currentSaved, "Current saved amount");

        if (startDate == null) throw new IllegalArgumentException("Start date cannot be null.");
        if (deadlineDate == null) throw new IllegalArgumentException("Deadline date cannot be null.");
        if (deadlineDate.isBefore(startDate)) throw new IllegalArgumentException("Deadline date cannot be before start date.");

        this.startDate = startDate;
        this.deadlineDate = deadlineDate;
    }

    public void addFunds(double amount)
    {
        double validAmount = requirePositiveFinite(amount, "Deposit amount");
        this.currentSaved = exactAdd(this.currentSaved, validAmount);
    }

    public double getRemainingAmount() {
        return Math.max(0.0, exactSubtract(targetAmount, currentSaved));
    }

    public double getCompletionPercentage() {
        return Math.min(100.0, (currentSaved / targetAmount) * 100.0);
    }

    public LocalDate estimateCompletionDate()
    {
        double remaining = getRemainingAmount();
        if (remaining <= 0.0) return LocalDate.now();
        if (currentSaved <= 0.0) return null;

        LocalDate today = LocalDate.now();
        long daysElapsed = ChronoUnit.DAYS.between(startDate, today);
        long effectiveDays = Math.max(1L, daysElapsed);
        double dailyPace = currentSaved / effectiveDays;
        double rawDaysNeeded = Math.ceil(remaining / dailyPace);
        long maxRepresentableDays = ChronoUnit.DAYS.between(today, LocalDate.MAX);
        if (!Double.isFinite(rawDaysNeeded) || rawDaysNeeded > maxRepresentableDays) return null;

        return today.plusDays((long) rawDaysNeeded);
    }

    public String getGoalName() {
        return goalName;
    }
    public void setGoalName(String goalName) {
        this.goalName = requireNonBlank(goalName, "Goal name");
    }
    public double getTargetAmount() {
        return targetAmount;
    }
    public void setTargetAmount(double targetAmount)
    {
        this.targetAmount = requirePositiveFinite(targetAmount, "Target amount");
    }

    public double getCurrentSaved() {
        return currentSaved;
    }
    public LocalDate getStartDate() {
        return startDate;
    }
    public LocalDate getDeadlineDate() {
        return deadlineDate;
    }

    public void setDeadlineDate(LocalDate deadlineDate)
    {
        if (deadlineDate == null) throw new IllegalArgumentException("Deadline date cannot be null.");
        if (deadlineDate.isBefore(this.startDate)) throw new IllegalArgumentException("Deadline date cannot be before start date.");

        this.deadlineDate = deadlineDate;
    }

    public SavingsGoal copy() {
        return new SavingsGoal(goalName, targetAmount, currentSaved, startDate, deadlineDate);
    }

    @Override
    public String toString()
    {
        LocalDate estimated = estimateCompletionDate();
        String estimatedText = (estimated == null) ? "N/A (No pace yet)" : estimated.toString();
        return String.format(
                "%s | Saved: PHP %,.2f / PHP %,.2f (%.1f%%) | Remaining: PHP %,.2f | Deadline: %s | Est. Completion: %s",
                goalName,
                currentSaved,
                targetAmount,
                getCompletionPercentage(),
                getRemainingAmount(),
                deadlineDate,
                estimatedText);
    }

    static String requireNonBlank(String value, String fieldName) {
        if (value == null || value.trim().isEmpty()) throw new IllegalArgumentException(fieldName + " cannot be null or blank.");
        return value.trim();
    }

    static double requirePositiveFinite(double value, String fieldName) {
        if (!Double.isFinite(value) || value <= 0.0) throw new IllegalArgumentException(fieldName + " must be a finite value greater than zero.");
        return value;
    }

    static double requireNonNegativeFinite(double value, String fieldName) {
        if (!Double.isFinite(value) || value < 0.0) throw new IllegalArgumentException(fieldName + " must be a finite value greater than or equal to zero.");
        return (value == 0.0) ? 0.0 : value;
    }

    static double exactAdd(double a, double b) {
        double result = BigDecimal.valueOf(a).add(BigDecimal.valueOf(b)).doubleValue();
        if (!Double.isFinite(result)) throw new ArithmeticException("Monetary calculation overflowed double range.");
        return (result == 0.0) ? 0.0 : result;
    }

    static double exactSubtract(double a, double b) {
        double result = BigDecimal.valueOf(a).subtract(BigDecimal.valueOf(b)).doubleValue();
        if (!Double.isFinite(result)) throw new ArithmeticException("Monetary calculation overflowed double range.");
        return (result == 0.0) ? 0.0 : result;
    }
}
