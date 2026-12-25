package nova.ledger;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import nova.common.ApiException;
import nova.common.Dtos;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LedgerService {
  private final JdbcTemplate db;

  public LedgerService(JdbcTemplate db) { this.db = db; }

  public void initSchema() {
    db.execute("create table if not exists journal(ref varchar(80) primary key,src bigint not null,"
        + "dst bigint not null,amount numeric(18,2) not null check (amount>0),memo varchar(250),"
        + "created timestamp default current_timestamp)");
    db.execute("create index if not exists idx_journal_src on journal(src,created)");
    db.execute("create index if not exists idx_journal_dst on journal(dst,created)");
  }

  public BigDecimal balance(long id) {
    return db.queryForObject(
        "select coalesce(sum(case when dst=? then amount else -amount end),0) from journal where src=? or dst=?",
        BigDecimal.class, id, id, id);
  }

  public Map<String, Object> find(String ref) {
    var rows = db.queryForList("select * from journal where ref=?", ref);
    return rows.isEmpty() ? null : rows.getFirst();
  }

  /**
   * Idempotent posting: the same reference with the same parties/amount returns the
   * original entry; the same reference with different details is a conflict.
   * Account 0 is the simulated bank itself.
   */
  @Transactional
  public Map<String, Object> post(Dtos.JournalEntry e) {
    ApiException.check(e.ref() != null && !e.ref().isBlank() && e.ref().length() <= 80, "Missing reference");
    ApiException.check(e.src() != e.dst() && e.amount() != null && e.amount().signum() > 0
        && e.amount().scale() <= 2, "Invalid payment");
    var existing = find(e.ref());
    if (existing != null) {
      boolean same = ((Number) existing.get("src")).longValue() == e.src()
          && ((Number) existing.get("dst")).longValue() == e.dst()
          && ((BigDecimal) existing.get("amount")).compareTo(e.amount()) == 0;
      if (!same) throw ApiException.conflict("Reference already used for a different payment");
      return existing;
    }
    if (e.src() != 0) {
      ApiException.check(balance(e.src()).compareTo(e.amount()) >= 0, "Insufficient funds");
    }
    db.update("insert into journal(ref,src,dst,amount,memo) values(?,?,?,?,?)",
        e.ref(), e.src(), e.dst(), e.amount(), e.memo() == null ? "" : e.memo());
    return find(e.ref());
  }

  public List<Map<String, Object>> history(long id, int limit, int offset) {
    int safeLimit = Math.min(Math.max(limit, 1), 200);
    int safeOffset = Math.max(offset, 0);
    return db.queryForList(
        "select * from journal where src=? or dst=? order by created desc, ref desc limit ? offset ?",
        id, id, safeLimit, safeOffset);
  }
}
