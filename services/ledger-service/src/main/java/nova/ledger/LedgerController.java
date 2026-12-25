package nova.ledger;

import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import nova.common.Dtos;
import nova.common.Internal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class LedgerController implements CommandLineRunner {
  private final LedgerService ledger;

  @Value("${nova.demo.enabled:true}")
  boolean demoEnabled;

  public LedgerController(LedgerService ledger) { this.ledger = ledger; }

  @Override
  public void run(String... args) {
    ledger.initSchema();
    if (demoEnabled) {
      for (long i = 10001; i <= 10002; i++) {
        ledger.post(new Dtos.JournalEntry("seed" + i, 0, i, new BigDecimal("85000"), "Opening deposit"));
        ledger.post(new Dtos.JournalEntry("bill" + i, i, 0, new BigDecimal("2450"), "Electricity bill"));
      }
    }
  }

  @GetMapping("/health")
  Map<String, String> health() { return Map.of("service", "ledger", "status", "up"); }

  @PostMapping("/internal/journal")
  Map<String, Object> post(@RequestBody Dtos.JournalEntry entry, HttpServletRequest req) {
    Internal.require(req);
    return ledger.post(entry);
  }

  @GetMapping("/internal/journal/{ref}")
  Map<String, Object> find(@PathVariable String ref, HttpServletRequest req) {
    Internal.require(req);
    var row = ledger.find(ref);
    return row == null ? Map.of("found", false) : row;
  }

  @GetMapping("/internal/balance/{id}")
  Map<String, Object> balance(@PathVariable long id, HttpServletRequest req) {
    Internal.require(req);
    return Map.of("id", id, "balance", ledger.balance(id));
  }

  @GetMapping("/internal/history/{id}")
  List<Map<String, Object>> history(
      @PathVariable long id,
      @RequestParam(defaultValue = "50") int limit,
      @RequestParam(defaultValue = "0") int offset,
      HttpServletRequest req) {
    Internal.require(req);
    return ledger.history(id, limit, offset);
  }
}
