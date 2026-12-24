package community.retail;

import java.util.Locale;

public final class InventoryCore {
    private InventoryCore() {}
    public enum Kind { PURCHASE, SALE }
    public static String sku(String input) {
        if (input == null) throw new IllegalArgumentException("SKU is required");
        String value = input.trim().toUpperCase(Locale.ROOT);
        if (!value.matches("[A-Z0-9][A-Z0-9_.-]{0,39}")) throw new IllegalArgumentException("SKU must be 1–40 letters, digits, dots, underscores or hyphens");
        return value;
    }
    public static String name(String input) {
        if (input == null || input.trim().isEmpty() || input.trim().length() > 120)
            throw new IllegalArgumentException("Product name must be 1–120 characters");
        return input.trim();
    }
    public static long lineTotal(int quantity, long unitPaise) {
        if (quantity <= 0 || quantity > 1_000_000 || unitPaise < 0 || unitPaise > 100_000_000L)
            throw new IllegalArgumentException("Quantity or price is out of supported range");
        return Math.multiplyExact(quantity, unitPaise);
    }
    public static int stockAfter(int current, int quantity, Kind kind) {
        if (current < 0 || quantity <= 0 || kind == null) throw new IllegalArgumentException("Quantity must be positive and movement type is required");
        if (kind == Kind.SALE && quantity > current) throw new IllegalStateException("Insufficient stock");
        try { return kind == Kind.PURCHASE ? Math.addExact(current, quantity) : current - quantity; }
        catch (ArithmeticException ex) { throw new IllegalArgumentException("Stock exceeds supported range"); }
    }
}
