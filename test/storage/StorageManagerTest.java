package storage;

import model.Account;
import model.ExpenseTransaction;
import model.IncomeTransaction;
import model.SavingsGoal;
import model.Transaction;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

public class StorageManagerTest {

    private static final double EPSILON = 1e-6;

    private static int passedCount = 0;
    private static int failedCount = 0;

    public static void main(String[] args) {
        System.out.println("============================================================");
        System.out.println(" CentSense StorageManager JSON Persistence Test Suite");
        System.out.println("============================================================");

        runTest("Constructor & saveData null/blank guards", StorageManagerTest::testValidationGuards);
        runTest("Missing and blank JSON files load as empty lists", StorageManagerTest::testMissingAndBlankFiles);
        runTest("Full polymorphic Account & Transaction JSON round-trip", StorageManagerTest::testRoundTripPersistence);
        runTest("Loaded accounts remain mutable and preserve invariants", StorageManagerTest::testLoadedAccountMutability);
        runTest("Corrupted JSON & unknown transaction type fail cleanly", StorageManagerTest::testCorruptedJsonRejection);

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

    private static void testValidationGuards() {
        assertThrows(IllegalArgumentException.class, () -> new StorageManager(null));
        assertThrows(IllegalArgumentException.class, () -> new StorageManager("   "));

        StorageManager manager = new StorageManager("data/test_unused.json");
        assertThrows(IllegalArgumentException.class, () -> manager.saveData(null));
        assertThrows(IllegalArgumentException.class, () -> manager.saveData(Arrays.asList((Account) null)));
    }

    private static void testMissingAndBlankFiles() {
        Path tempDir = createTempDir();
        try {
            Path missingFile = tempDir.resolve("nonexistent.json");
            StorageManager missingManager = new StorageManager(missingFile.toString());
            List<Account> missingLoaded = missingManager.loadData();
            assertEquals(0, missingLoaded.size(), "Missing file must load as empty list");

            Path blankFile = tempDir.resolve("blank.json");
            writeUtf8(blankFile, "   \n\t  ");
            StorageManager blankManager = new StorageManager(blankFile.toString());
            List<Account> blankLoaded = blankManager.loadData();
            assertEquals(0, blankLoaded.size(), "Blank file must load as empty list");
        } finally {
            deleteRecursively(tempDir);
        }
    }

    private static void testRoundTripPersistence() {
        Path tempDir = createTempDir();
        try {
            Path nestedFile = tempDir.resolve("nested").resolve("centsense_roundtrip.json");
            StorageManager manager = new StorageManager(nestedFile.toString());

            LocalDate start = LocalDate.of(2026, 11, 1);
            LocalDate deadline = LocalDate.of(2026, 12, 31);

            Account cash = new Account("ACC-CASH", "Cash Wallet", 1000.0, 500.0,
                    new SavingsGoal("Textbooks", 2000.0, start, deadline));
            cash.addTransaction(new IncomeTransaction("INC-001", 1500.0, start.plusDays(1), "Allowance", "Parents"));
            cash.addTransaction(new ExpenseTransaction("EXP-001", 250.50, start.plusDays(2), "Lunch", "Food", "NEED"));
            cash.addTransaction(new ExpenseTransaction("EXP-002", 149.50, start.plusDays(3), "Movie", "Leisure", "WANT"));
            cash.depositToGoal(400.0);

            Account gcash = new Account("ACC-GCASH", "GCash", 500.0, 300.0,
                    new SavingsGoal("Emergency", 3000.0, start, deadline));

            manager.saveData(Arrays.asList(cash, gcash));
            assertTrue(Files.exists(nestedFile), "Nested JSON file should have been created");

            String rawJson = readUtf8(nestedFile);
            assertTrue(rawJson.contains("\"type\": \"INCOME\""), "JSON must include INCOME type discriminator");
            assertTrue(rawJson.contains("\"type\": \"EXPENSE\""), "JSON must include EXPENSE type discriminator");

            List<Account> loaded = manager.loadData();
            assertEquals(2, loaded.size(), "Expected 2 accounts after reload");

            Account loadedCash = loaded.get(0);
            assertEquals("ACC-CASH", loadedCash.getAccountId(), "Account ID mismatch");
            assertEquals("Cash Wallet", loadedCash.getAccountName(), "Account name mismatch");
            assertClose(1700.0, loadedCash.getBalance(), "Reloaded balance mismatch (1000 + 1500 - 250.5 - 149.5 - 400)");
            assertClose(500.0, loadedCash.getEmergencyBuffer(), "Emergency buffer mismatch");
            assertEquals("Textbooks", loadedCash.getSavingsGoal().getGoalName(), "Goal name mismatch");
            assertClose(400.0, loadedCash.getSavingsGoal().getCurrentSaved(), "Goal saved mismatch");
            assertEquals(start, loadedCash.getSavingsGoal().getStartDate(), "Goal startDate mismatch");
            assertEquals(deadline, loadedCash.getSavingsGoal().getDeadlineDate(), "Goal deadlineDate mismatch");

            List<Transaction> txs = loadedCash.getTransactions();
            assertEquals(4, txs.size(), "Expected 4 transactions after reload");
            assertTrue(txs.get(0) instanceof IncomeTransaction, "First tx must deserialize as IncomeTransaction");
            assertEquals("Parents", ((IncomeTransaction) txs.get(0)).getSource(), "Income source mismatch");
            assertTrue(txs.get(1) instanceof ExpenseTransaction, "Second tx must deserialize as ExpenseTransaction");
            assertEquals("NEED", ((ExpenseTransaction) txs.get(1)).getPriorityTag(), "Priority NEED mismatch");
            assertEquals("WANT", ((ExpenseTransaction) txs.get(2)).getPriorityTag(), "Priority WANT mismatch");
            assertEquals("SAVINGS", ((ExpenseTransaction) txs.get(3)).getPriorityTag(), "Priority SAVINGS mismatch");
        } finally {
            deleteRecursively(tempDir);
        }
    }

    private static void testLoadedAccountMutability() {
        Path tempDir = createTempDir();
        try {
            Path jsonFile = tempDir.resolve("mutable.json");
            StorageManager manager = new StorageManager(jsonFile.toString());

            LocalDate today = LocalDate.now();
            Account wallet = new Account("ACC-MUT", "Wallet", 1000.0, 200.0,
                    new SavingsGoal("Trip", 2000.0, today, today.plusDays(20)));
            wallet.addTransaction(new IncomeTransaction("INC-M1", 500.0, today, "Bonus", "Work"));
            manager.saveData(Arrays.asList(wallet));

            List<Account> reloaded = manager.loadData();
            Account loadedWallet = reloaded.get(0);

            assertThrows(IllegalArgumentException.class,
                    () -> loadedWallet.addTransaction(new IncomeTransaction("INC-M1", 100.0, today, "Dup", "Work")));

            loadedWallet.addTransaction(new ExpenseTransaction(300.0, today, "Dinner", "Food", "NEED"));
            loadedWallet.depositToGoal(200.0);
            assertClose(1000.0, loadedWallet.getBalance(), "Balance after post-load mutations");
            assertClose(200.0, loadedWallet.getSavingsGoal().getCurrentSaved(), "Goal saved after post-load deposit");
        } finally {
            deleteRecursively(tempDir);
        }
    }

    private static void testCorruptedJsonRejection() {
        Path tempDir = createTempDir();
        try {
            Path malformed = tempDir.resolve("malformed.json");
            writeUtf8(malformed, "{ not valid json");
            StorageManager malformedManager = new StorageManager(malformed.toString());
            assertThrows(RuntimeException.class, malformedManager::loadData);

            Path unknownType = tempDir.resolve("unknown_type.json");
            writeUtf8(unknownType, """
                    [
                      {
                        "accountId": "ACC-1",
                        "accountName": "Test",
                        "balance": 100.0,
                        "emergencyBuffer": 0.0,
                        "savingsGoal": {
                          "goalName": "Goal",
                          "targetAmount": 500.0,
                          "currentSaved": 0.0,
                          "startDate": "2026-12-01",
                          "deadlineDate": "2026-12-31"
                        },
                        "transactions": [
                          {
                            "type": "CRYPTO_SWAP",
                            "transactionId": "TX-1",
                            "amount": 50.0,
                            "date": "2026-12-01",
                            "description": "Invalid"
                          }
                        ]
                      }
                    ]
                    """);
            StorageManager unknownTypeManager = new StorageManager(unknownType.toString());
            assertThrows(RuntimeException.class, unknownTypeManager::loadData);
        } finally {
            deleteRecursively(tempDir);
        }
    }

    private static Path createTempDir() {
        try {
            return Files.createTempDirectory("centsense-storage-test-");
        } catch (IOException ex) {
            throw new RuntimeException(ex);
        }
    }

    private static void writeUtf8(Path path, String content) {
        try {
            Files.writeString(path, content, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new RuntimeException(ex);
        }
    }

    private static String readUtf8(Path path) {
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new RuntimeException(ex);
        }
    }

    private static void deleteRecursively(Path dir) {
        if (dir == null || !Files.exists(dir)) {
            return;
        }
        try (var paths = Files.walk(dir)) {
            paths.sorted((a, b) -> b.compareTo(a))
                    .forEach(p -> {
                        try {
                            Files.deleteIfExists(p);
                        } catch (IOException ignored) {
                        }
                    });
        } catch (IOException ignored) {
        }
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
