package storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;
import com.google.gson.reflect.TypeToken;
import model.Account;
import model.ExpenseTransaction;
import model.IncomeTransaction;
import model.SavingsGoal;
import model.Transaction;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

public class StorageManager {

    public static final String DEFAULT_FILE_PATH = "data/centsense_data.json";
    private static final String TYPE_FIELD = "type";
    private static final String TYPE_INCOME = "INCOME";
    private static final String TYPE_EXPENSE = "EXPENSE";

    private String filePath;
    private final Gson gson;

    public StorageManager() {
        this(DEFAULT_FILE_PATH);
    }

    public StorageManager(String filePath) {
        if (filePath == null || filePath.trim().isEmpty()) {
            throw new IllegalArgumentException("Storage file path cannot be null or blank.");
        }
        this.filePath = filePath.trim();
        this.gson = buildGson();
    }

    private static Gson buildGson() {
        return new GsonBuilder()
                .setPrettyPrinting()
                .registerTypeAdapter(LocalDate.class, new LocalDateAdapter())
                .registerTypeAdapter(SavingsGoal.class, new SavingsGoalAdapter())
                .registerTypeAdapter(Transaction.class, new TransactionAdapter())
                .registerTypeAdapter(Account.class, new AccountAdapter())
                .create();
    }

    public void saveData(List<Account> accounts) {
        if (accounts == null) {
            throw new IllegalArgumentException("Accounts list cannot be null.");
        }
        for (Account account : accounts) {
            if (account == null) {
                throw new IllegalArgumentException("Accounts list cannot contain null entries.");
            }
        }

        Path target = Path.of(filePath);
        Path parent = target.getParent();
        try {
            if (parent != null) {
                Files.createDirectories(parent);
            }
            String json = gson.toJson(accounts);
            Path tempDir = (parent != null) ? parent : Path.of(".");
            Path tempFile = Files.createTempFile(tempDir, "centsense-", ".tmp");
            try {
                Files.writeString(tempFile, json, StandardCharsets.UTF_8);
                Files.move(tempFile, target, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(tempFile);
            }
        } catch (IOException ex) {
            throw new RuntimeException("Failed to save data to '" + filePath + "': " + ex.getMessage(), ex);
        }
    }

    public List<Account> loadData() {
        Path target = Path.of(filePath);
        if (!Files.exists(target)) {
            return new ArrayList<>();
        }
        try {
            String content = Files.readString(target, StandardCharsets.UTF_8);
            if (content.trim().isEmpty()) {
                return new ArrayList<>();
            }
            Type listType = new TypeToken<List<Account>>() { }.getType();
            List<Account> loaded = gson.fromJson(content, listType);
            if (loaded == null) {
                return new ArrayList<>();
            }
            for (Account account : loaded) {
                if (account == null) {
                    throw new JsonParseException("Persisted data contains a null account entry.");
                }
                if (account.getSavingsGoal() == null) {
                    throw new JsonParseException(
                            "Account '" + account.getAccountId() + "' is missing its required SavingsGoal.");
                }
            }
            return new ArrayList<>(loaded);
        } catch (IOException | JsonParseException | IllegalArgumentException ex) {
            throw new RuntimeException("Failed to load data from '" + filePath + "': " + ex.getMessage(), ex);
        }
    }

    public String getFilePath() {
        return filePath;
    }

    private static final class LocalDateAdapter
            implements JsonSerializer<LocalDate>, JsonDeserializer<LocalDate> {

        @Override
        public JsonElement serialize(LocalDate src, Type typeOfSrc, JsonSerializationContext context) {
            return new JsonPrimitive(src.toString());
        }

        @Override
        public LocalDate deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context)
                throws JsonParseException {
            if (json == null || !json.isJsonPrimitive()) {
                throw new JsonParseException("Expected ISO-8601 date string for LocalDate.");
            }
            try {
                return LocalDate.parse(json.getAsString());
            } catch (DateTimeParseException ex) {
                throw new JsonParseException("Invalid LocalDate value: " + json.getAsString(), ex);
            }
        }
    }

    private static final class TransactionAdapter
            implements JsonSerializer<Transaction>, JsonDeserializer<Transaction> {

        @Override
        public JsonElement serialize(Transaction src, Type typeOfSrc, JsonSerializationContext context) {
            JsonObject obj = new JsonObject();
            if (src instanceof IncomeTransaction income) {
                obj.addProperty(TYPE_FIELD, TYPE_INCOME);
                writeBaseFields(obj, income, context);
                obj.addProperty("source", income.getSource());
            } else if (src instanceof ExpenseTransaction expense) {
                obj.addProperty(TYPE_FIELD, TYPE_EXPENSE);
                writeBaseFields(obj, expense, context);
                obj.addProperty("category", expense.getCategory());
                obj.addProperty("priorityTag", expense.getPriorityTag());
            } else {
                throw new JsonParseException("Unsupported Transaction subclass: " + src.getClass().getName());
            }
            return obj;
        }

        private static void writeBaseFields(JsonObject obj, Transaction tx, JsonSerializationContext context) {
            obj.addProperty("transactionId", tx.getTransactionId());
            obj.addProperty("amount", tx.getAmount());
            obj.add("date", context.serialize(tx.getDate(), LocalDate.class));
            obj.addProperty("description", tx.getDescription());
        }

        @Override
        public Transaction deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context)
                throws JsonParseException {
            if (json == null || !json.isJsonObject()) {
                throw new JsonParseException("Expected JSON object for Transaction.");
            }
            JsonObject obj = json.getAsJsonObject();
            String type = requireString(obj, TYPE_FIELD, "transaction");
            String transactionId = requireString(obj, "transactionId", "transaction");
            double amount = requireDouble(obj, "amount", "transaction");
            LocalDate date = context.deserialize(requireMember(obj, "date", "transaction"), LocalDate.class);
            String description = requireString(obj, "description", "transaction");

            return switch (type) {
                case TYPE_INCOME -> {
                    String source = requireString(obj, "source", "transaction");
                    yield new IncomeTransaction(transactionId, amount, date, description, source);
                }
                case TYPE_EXPENSE -> {
                    String category = requireString(obj, "category", "transaction");
                    String priorityTag = requireString(obj, "priorityTag", "transaction");
                    yield new ExpenseTransaction(transactionId, amount, date, description, category, priorityTag);
                }
                default -> throw new JsonParseException("Unknown Transaction type discriminator: '" + type + "'");
            };
        }
    }

    private static final class SavingsGoalAdapter
            implements JsonSerializer<SavingsGoal>, JsonDeserializer<SavingsGoal> {

        @Override
        public JsonElement serialize(SavingsGoal src, Type typeOfSrc, JsonSerializationContext context) {
            JsonObject obj = new JsonObject();
            obj.addProperty("goalName", src.getGoalName());
            obj.addProperty("targetAmount", src.getTargetAmount());
            obj.addProperty("currentSaved", src.getCurrentSaved());
            obj.add("startDate", context.serialize(src.getStartDate(), LocalDate.class));
            obj.add("deadlineDate", context.serialize(src.getDeadlineDate(), LocalDate.class));
            return obj;
        }

        @Override
        public SavingsGoal deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context)
                throws JsonParseException {
            if (json == null || !json.isJsonObject()) {
                throw new JsonParseException("Expected JSON object for SavingsGoal.");
            }
            JsonObject obj = json.getAsJsonObject();
            String goalName = requireString(obj, "goalName", "savingsGoal");
            double targetAmount = requireDouble(obj, "targetAmount", "savingsGoal");
            double currentSaved = requireDouble(obj, "currentSaved", "savingsGoal");
            LocalDate startDate = context.deserialize(requireMember(obj, "startDate", "savingsGoal"), LocalDate.class);
            LocalDate deadlineDate = context.deserialize(requireMember(obj, "deadlineDate", "savingsGoal"), LocalDate.class);
            return new SavingsGoal(goalName, targetAmount, currentSaved, startDate, deadlineDate);
        }
    }

    private static final class AccountAdapter
            implements JsonSerializer<Account>, JsonDeserializer<Account> {

        @Override
        public JsonElement serialize(Account src, Type typeOfSrc, JsonSerializationContext context) {
            JsonObject obj = new JsonObject();
            obj.addProperty("accountId", src.getAccountId());
            obj.addProperty("accountName", src.getAccountName());
            obj.addProperty("balance", src.getBalance());
            obj.addProperty("emergencyBuffer", src.getEmergencyBuffer());
            obj.add("savingsGoal", context.serialize(src.getSavingsGoal(), SavingsGoal.class));

            JsonArray txArray = new JsonArray();
            for (Transaction tx : src.getTransactions()) {
                txArray.add(context.serialize(tx, Transaction.class));
            }
            obj.add("transactions", txArray);
            return obj;
        }

        @Override
        public Account deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context)
                throws JsonParseException {
            if (json == null || !json.isJsonObject()) {
                throw new JsonParseException("Expected JSON object for Account.");
            }
            JsonObject obj = json.getAsJsonObject();
            String accountId = requireString(obj, "accountId", "account");
            String accountName = requireString(obj, "accountName", "account");
            double balance = requireDouble(obj, "balance", "account");
            double emergencyBuffer = requireDouble(obj, "emergencyBuffer", "account");
            SavingsGoal savingsGoal = context.deserialize(requireMember(obj, "savingsGoal", "account"), SavingsGoal.class);

            List<Transaction> transactions = new ArrayList<>();
            JsonElement txElement = obj.get("transactions");
            if (txElement != null && !txElement.isJsonNull()) {
                if (!txElement.isJsonArray()) {
                    throw new JsonParseException("Expected array for account field: 'transactions'");
                }
                for (JsonElement item : txElement.getAsJsonArray()) {
                    transactions.add(context.deserialize(item, Transaction.class));
                }
            }
            return Account.restore(accountId, accountName, balance, emergencyBuffer, savingsGoal, transactions);
        }
    }

    private static JsonElement requireMember(JsonObject obj, String field, String owner) {
        JsonElement element = obj.get(field);
        if (element == null || element.isJsonNull()) {
            throw new JsonParseException("Missing required " + owner + " field: '" + field + "'");
        }
        return element;
    }

    private static String requireString(JsonObject obj, String field, String owner) {
        JsonElement element = requireMember(obj, field, owner);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new JsonParseException("Expected string for " + owner + " field: '" + field + "'");
        }
        return element.getAsString();
    }

    private static double requireDouble(JsonObject obj, String field, String owner) {
        JsonElement element = requireMember(obj, field, owner);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new JsonParseException("Expected number for " + owner + " field: '" + field + "'");
        }
        return element.getAsDouble();
    }
}
