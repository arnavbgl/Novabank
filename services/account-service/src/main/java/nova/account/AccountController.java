package nova.account;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import nova.common.ApiException;
import nova.common.Internal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AccountController implements CommandLineRunner {
  private final JdbcTemplate db;

  @Value("${nova.demo.enabled:true}")
  boolean demoEnabled;

  public AccountController(JdbcTemplate db) { this.db = db; }

  @Override
  public void run(String... args) {
    db.execute("create table if not exists accounts(id bigint primary key,"
        + "kyc varchar(20) not null default 'Required' check (kyc in ('Required','Pending','Verified')),"
        + "frozen boolean not null default false,created timestamp default current_timestamp)");
    if (demoEnabled) {
      for (long i = 10001; i <= 10002; i++) {
        db.update("merge into accounts(id,kyc,frozen) key(id) values(?,'Verified',false)", i);
      }
    }
  }

  @GetMapping("/health")
  Map<String, String> health() { return Map.of("service", "account", "status", "up"); }

  @PostMapping("/internal/accounts/{id}/ensure")
  @Transactional
  Map<String, Object> ensure(@PathVariable long id, HttpServletRequest req) {
    Internal.require(req);
    if (db.queryForList("select id from accounts where id=?", id).isEmpty()) {
      db.update("insert into accounts(id) values(?)", id);
    }
    return get(id, req);
  }

  @GetMapping("/internal/accounts/{id}")
  Map<String, Object> get(@PathVariable long id, HttpServletRequest req) {
    Internal.require(req);
    var rows = db.queryForList("select * from accounts where id=?", id);
    if (rows.isEmpty()) throw ApiException.badRequest("Unknown account");
    return rows.getFirst();
  }

  @PostMapping("/internal/accounts/{id}/kyc-status")
  @Transactional
  Map<String, Object> kycStatus(@PathVariable long id, @RequestBody Map<String, String> body, HttpServletRequest req) {
    Internal.require(req);
    String status = body.get("status");
    ApiException.check(status != null && java.util.Set.of("Required", "Pending", "Verified").contains(status), "Invalid KYC status");
    ensure(id, req);
    // Conditional transitions guard against double approval / stale submissions.
    int updated = switch (status) {
      case "Pending" -> db.update("update accounts set kyc='Pending' where id=? and kyc='Required' and frozen=false", id);
      case "Verified" -> db.update("update accounts set kyc='Verified' where id=? and kyc='Pending' and frozen=false", id);
      default -> db.update("update accounts set kyc='Required' where id=?", id);
    };
    ApiException.check(updated == 1, "Account state does not allow this KYC transition");
    return get(id, req);
  }

  @PostMapping("/internal/accounts/{id}/freeze-toggle")
  @Transactional
  Map<String, Object> freezeToggle(@PathVariable long id, HttpServletRequest req) {
    var actor = Internal.actor(req);
    Internal.requireRole(actor, "Admin");
    ApiException.check(db.update("update accounts set frozen=not frozen where id=?", id) == 1, "Unknown account");
    return get(id, req);
  }

  @GetMapping("/internal/accounts/{id}/active")
  Map<String, Object> active(@PathVariable long id, HttpServletRequest req) {
    Internal.require(req);
    var rows = db.queryForList(
        "select id from accounts where id=? and kyc='Verified' and frozen=false", id);
    ApiException.check(!rows.isEmpty(), "Account restricted or unavailable");
    return Map.of("id", id, "active", true);
  }
}
