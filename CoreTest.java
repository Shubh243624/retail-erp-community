package community.retail;
public class CoreTest {
    static void eq(Object actual,Object expected) {
        if(!actual.equals(expected)) throw new AssertionError(actual+" != "+expected);
    }
    static void rejects(Runnable f, Class<? extends Exception> type) {
        try { f.run(); } catch(Exception e) { if(type.isInstance(e)) return; throw new AssertionError(e); }
        throw new AssertionError("Expected "+type);
    }
    public static void main(String[] args) {
        eq(InventoryCore.sku("  mat-001 "),"MAT-001");
        eq(InventoryCore.name(" Sample item "),"Sample item");
        eq(InventoryCore.stockAfter(0,10,InventoryCore.Kind.PURCHASE),10);
        eq(InventoryCore.stockAfter(10,7,InventoryCore.Kind.SALE),3);
        eq(InventoryCore.stockAfter(10,10,InventoryCore.Kind.SALE),0);
        rejects(()->InventoryCore.stockAfter(2,3,InventoryCore.Kind.SALE),IllegalStateException.class);
        rejects(()->InventoryCore.stockAfter(2,0,InventoryCore.Kind.PURCHASE),IllegalArgumentException.class);
        rejects(()->InventoryCore.stockAfter(2,-1,InventoryCore.Kind.SALE),IllegalArgumentException.class);
        rejects(()->InventoryCore.stockAfter(Integer.MAX_VALUE,1,InventoryCore.Kind.PURCHASE),IllegalArgumentException.class);
        rejects(()->InventoryCore.sku("a b"),IllegalArgumentException.class);
        rejects(()->InventoryCore.name(" "),IllegalArgumentException.class);
        rejects(()->InventoryCore.stockAfter(0,1,null),IllegalArgumentException.class);
        System.out.println("12 inventory checks passed");
    }
}
