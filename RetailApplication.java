package community.retail;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Comparator;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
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
record QuoteLineInput(String sku,int quantity,long unitPaise) {}
record QuoteInput(String reference,List<QuoteLineInput> lines) {}
record QuoteLine(String sku,int quantity,long unitPaise,long totalPaise) {}
record Quote(long id,String reference,String status,long totalPaise,Instant createdAt,List<QuoteLine> lines) {}
record Invoice(long id,long quoteId,String reference,long totalPaise,Instant createdAt,List<QuoteLine> lines) {}

// Local, single-user bearer authentication. No stored credentials or cookies.
@Component
class ApiTokenFilter extends OncePerRequestFilter {
    private final byte[] expected;
    ApiTokenFilter(@Value("${APP_TOKEN}") String configured) {
        if (configured.length() < 24) throw new IllegalArgumentException("APP_TOKEN must have at least 24 characters");
        expected = ("Bearer " + configured).getBytes(StandardCharsets.UTF_8);
    }
    @Override protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getServletPath().startsWith("/api/");
    }
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain) throws ServletException,IOException {
        String supplied = request.getHeader("Authorization");
        response.setHeader("Cache-Control","no-store");
        if (supplied == null || !MessageDigest.isEqual(expected,supplied.getBytes(StandardCharsets.UTF_8))) {
            response.setStatus(401);
            response.setContentType("application/json");
            response.getWriter().write("{\"message\":\"Valid access token required\"}");
            return;
        }
        chain.doFilter(request,response);
    }
}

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

@Service
class BillingService {
    private final JdbcTemplate db;
    private final InventoryService inventory;
    BillingService(JdbcTemplate db,InventoryService inventory){this.db=db;this.inventory=inventory;}
    private List<QuoteLine> lines(long quoteId){
        return db.query("SELECT sku,quantity,unit_paise,total_paise FROM quote_line WHERE quote_id=? ORDER BY sku",
            (r,n)->new QuoteLine(r.getString(1),r.getInt(2),r.getLong(3),r.getLong(4)),quoteId);
    }
    List<Quote> quotes(){
        var rows=db.query("SELECT id,reference,status,total_paise,created_at FROM quote ORDER BY id DESC LIMIT 100",
            (r,n)->new Quote(r.getLong(1),r.getString(2),r.getString(3),r.getLong(4),r.getTimestamp(5).toInstant(),List.of()));
        return rows.stream().map(q->new Quote(q.id(),q.reference(),q.status(),q.totalPaise(),q.createdAt(),lines(q.id()))).toList();
    }
    List<Invoice> invoices(){
        var rows=db.query("SELECT id,quote_id,reference,total_paise,created_at FROM invoice ORDER BY id DESC LIMIT 100",
            (r,n)->new Invoice(r.getLong(1),r.getLong(2),r.getString(3),r.getLong(4),r.getTimestamp(5).toInstant(),List.of()));
        return rows.stream().map(i->new Invoice(i.id(),i.quoteId(),i.reference(),i.totalPaise(),i.createdAt(),lines(i.quoteId()))).toList();
    }
    @Transactional
    public Quote create(QuoteInput input){
        String reference=InventoryCore.name(input.reference());
        if(input.lines()==null || input.lines().isEmpty() || input.lines().size()>50) throw new IllegalArgumentException("A quotation needs 1–50 lines");
        var seen=new HashSet<String>();
        var lines=new ArrayList<QuoteLine>();
        long total=0;
        for(var line:input.lines()){
            if(line==null) throw new IllegalArgumentException("Invalid quotation line");
            String sku=InventoryCore.sku(line.sku());
            if(!seen.add(sku)) throw new IllegalArgumentException("Duplicate SKU in quote");
            if(db.queryForObject("SELECT count(*) FROM product WHERE sku=?",Long.class,sku)==0) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Unknown SKU");
            long amount=InventoryCore.lineTotal(line.quantity(),line.unitPaise());
            total=Math.addExact(total,amount);
            lines.add(new QuoteLine(sku,line.quantity(),line.unitPaise(),amount));
        }
        final long sum=total;
        Quote q=db.queryForObject("INSERT INTO quote(reference,total_paise) VALUES (?,?) RETURNING id,created_at",
            (r,n)->new Quote(r.getLong(1),reference,"OPEN",sum,r.getTimestamp(2).toInstant(),List.copyOf(lines)),reference,total);
        for(var line:lines) db.update("INSERT INTO quote_line(quote_id,sku,quantity,unit_paise,total_paise) VALUES (?,?,?,?,?)",
            q.id(),line.sku(),line.quantity(),line.unitPaise(),line.totalPaise());
        return q;
    }
    @Transactional
    public Invoice convert(long quoteId){
        var results=db.query("SELECT id,reference,status,total_paise,created_at FROM quote WHERE id=? FOR UPDATE",
            (r,n)->new Quote(r.getLong(1),r.getString(2),r.getString(3),r.getLong(4),r.getTimestamp(5).toInstant(),List.of()),quoteId);
        if(results.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Unknown quotation");
        Quote q=results.getFirst();
        if(!q.status().equals("OPEN")) throw new IllegalStateException("Quotation already converted");
        // Lock stock in a consistent SKU order; rollback all movements if any line fails.
        var items=lines(q.id()).stream().sorted(Comparator.comparing(QuoteLine::sku)).toList();
        for(var line:items) inventory.move(new MovementRequest(line.sku(),InventoryCore.Kind.SALE,line.quantity()));
        Invoice invoice=db.queryForObject("INSERT INTO invoice(quote_id,reference,total_paise) VALUES (?,?,?) RETURNING id,created_at",
            (r,n)->new Invoice(r.getLong(1),q.id(),q.reference(),q.totalPaise(),r.getTimestamp(2).toInstant(),items),q.id(),q.reference(),q.totalPaise());
        db.update("UPDATE quote SET status='INVOICED' WHERE id=?",q.id());
        return invoice;
    }
}

@RestController
@RequestMapping("/api")
class InventoryController {
    private final InventoryService inventory;
    private final BillingService billing;
    InventoryController(InventoryService inventory,BillingService billing) { this.inventory = inventory; this.billing=billing; }
    @GetMapping("/quotes") List<Quote> quotes(){return billing.quotes();}
    @PostMapping("/quotes") @ResponseStatus(HttpStatus.CREATED) Quote quote(@RequestBody QuoteInput q){return billing.create(q);}
    @PostMapping("/quotes/{id}/convert") @ResponseStatus(HttpStatus.CREATED) Invoice convert(@PathVariable long id){return billing.convert(id);}
    @GetMapping("/invoices") List<Invoice> invoices(){return billing.invoices();}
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
