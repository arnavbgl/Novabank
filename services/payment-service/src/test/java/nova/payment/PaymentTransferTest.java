package nova.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.math.BigDecimal;
import java.util.UUID;
import nova.common.Dtos;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class PaymentTransferTest {
  @Test
  void transferChecksAccountsAndPostsToLedgerOnce() {
    var ds = new DriverManagerDataSource(
        "jdbc:h2:mem:payment-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
    var builder = RestClient.builder();
    var server = MockRestServiceServer.bindTo(builder).build();
    var controller = new PaymentController(new JdbcTemplate(ds), builder);
    String ref = UUID.randomUUID().toString();

    server.expect(requestTo("http://127.0.0.1:8084/internal/journal/" + ref))
        .andRespond(withSuccess("{\"found\":false}", MediaType.APPLICATION_JSON));
    server.expect(requestTo("http://127.0.0.1:8083/internal/accounts/10001/active"))
        .andRespond(withSuccess("{\"active\":true}", MediaType.APPLICATION_JSON));
    server.expect(requestTo("http://127.0.0.1:8083/internal/accounts/10002/active"))
        .andRespond(withSuccess("{\"active\":true}", MediaType.APPLICATION_JSON));
    server.expect(requestTo("http://127.0.0.1:8084/internal/journal"))
        .andRespond(withSuccess(
            "{\"ref\":\"" + ref + "\",\"src\":10001,\"dst\":10002,\"amount\":100}",
            MediaType.APPLICATION_JSON));

    var req = new MockHttpServletRequest();
    req.addHeader("X-Internal-Key", "nova-internal-demo");
    req.addHeader("X-Actor-Id", "10001");
    req.addHeader("X-Actor-Role", "Customer");
    req.addHeader("X-Actor-Name", "Aarav Shah");
    req.addHeader("X-Actor-Email", "customer@nova.test");

    var result = controller.transfer(
        new Dtos.Action("Transfer", 10002, "Demo", new BigDecimal("100"), ref, null, null, null, null, null),
        req);
    assertEquals(ref, result.get("ref"));
    server.verify();
  }
}
