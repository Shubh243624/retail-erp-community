package community.retail;

import java.time.Instant;
import java.util.List;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@SpringBootApplication
public class RetailApplication {
    public static void main(String[] args) { SpringApplication.run(RetailApplication.class, args); }
}

record Product(String sku, String name, int stock) {}
record NewProduct(String sku, String name) {}
record MovementRequest(String sku, InventoryCore.Kind kind, int quantity) {}
record Movement(long id, String sku, String kind, int quantity, int balance, Instant recordedAt) {}
record Problem(String message) {}

@Service
class InventoryService {
    private final JdbcTemplate db;
    InventoryService(JdbcTemplate db) { this.db = db; }

    List<Product> products() {
        return db.query("SELECT sku,name,stock FROM product ORDER BY sku",
            (rs,n) -> new Product(rs.getString("sku"),rs.getString("name"),rs.getInt("stock")));
    }
    Product add(NewProduct input) {
        String sku = InventoryCore.sku(input.sku());
        String name = InventoryCore.name(input.name());
        db.update("INSERT INTO product(sku,name,stock) VALUES (?,?,0)", sku,name);
        return new Product(sku,name,0);
    }
    @Transactional
    public Movement move(MovementRequest input) {
        String sku = InventoryCore.sku(input.sku());
        var current = db.query("SELECT stock FROM product WHERE sku=? FOR UPDATE",
            (rs,n) -> rs.getInt("stock"),sku);
        if (current.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Unknown SKU");
        int balance = InventoryCore.stockAfter(current.getFirst(),input.quantity(),input.kind());
        db.update("UPDATE product SET stock=? WHERE sku=?",balance,sku);
        return db.queryForObject("""
            INSERT INTO movement(sku,kind,quantity,balance) VALUES (?,?,?,?)
            RETURNING id,sku,kind,quantity,balance,recorded_at
            """, (rs,n) -> new Movement(rs.getLong("id"),rs.getString("sku"),rs.getString("kind"),
            rs.getInt("quantity"),rs.getInt("balance"),rs.getTimestamp("recorded_at").toInstant()),
            sku,input.kind().name(),input.quantity(),balance);
    }
    List<Movement> recent() {
        return db.query("SELECT id,sku,kind,quantity,balance,recorded_at FROM movement ORDER BY id DESC LIMIT 100",
            (rs,n) -> new Movement(rs.getLong("id"),rs.getString("sku"),rs.getString("kind"),
            rs.getInt("quantity"),rs.getInt("balance"),rs.getTimestamp("recorded_at").toInstant()));
    }
}

@RestController
@RequestMapping("/api")
class InventoryController {
    private final InventoryService inventory;
    InventoryController(InventoryService inventory) { this.inventory = inventory; }
    @GetMapping("/products") List<Product> products() { return inventory.products(); }
    @PostMapping("/products") @ResponseStatus(HttpStatus.CREATED)
    Product add(@RequestBody NewProduct p) { return inventory.add(p); }
    @GetMapping("/movements") List<Movement> recent() { return inventory.recent(); }
    @PostMapping("/movements") @ResponseStatus(HttpStatus.CREATED)
    Movement move(@RequestBody MovementRequest m) { return inventory.move(m); }
    @ExceptionHandler(IllegalArgumentException.class) @ResponseStatus(HttpStatus.BAD_REQUEST)
    Problem bad(IllegalArgumentException ex) { return new Problem(ex.getMessage()); }
    @ExceptionHandler(IllegalStateException.class) @ResponseStatus(HttpStatus.CONFLICT)
    Problem conflict(IllegalStateException ex) { return new Problem(ex.getMessage()); }
    @ExceptionHandler(DuplicateKeyException.class) @ResponseStatus(HttpStatus.CONFLICT)
    Problem duplicate() { return new Problem("SKU already exists"); }
}
