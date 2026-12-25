package nova.gateway;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import nova.common.Dtos;
import nova.common.GlobalErrorHandler;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

class GatewayRoutingTest {
  @Test
  void transferActionRoutesToPaymentServiceAndAudits() {
    var builder = RestClient.builder();
    var server = MockRestServiceServer.bindTo(builder).build();
    var gateway = new GatewayController(builder);
    String ref = UUID.randomUUID().toString();

    server.expect(requestTo("http://127.0.0.1:8081/me"))
        .andRespond(withSuccess(
            "{\"id\":10001,\"name\":\"Aarav Shah\",\"email\":\"customer@nova.test\",\"role\":\"Customer\"}",
            MediaType.APPLICATION_JSON));
    server.expect(requestTo("http://127.0.0.1:8085/internal/transfer"))
        .andRespond(withSuccess("{\"ref\":\"" + ref + "\"}", MediaType.APPLICATION_JSON));
    server.expect(requestTo("http://127.0.0.1:8089/internal/audit"))
        .andRespond(withSuccess("{\"recorded\":true}", MediaType.APPLICATION_JSON));

    var result = gateway.action("token",
        new Dtos.Action("Transfer", 10002, "Demo", new BigDecimal("100"), ref, null, null, null, null, null));
    assertEquals(ref, result.get("ref"));
    server.verify();
  }

  private void expectMe(MockRestServiceServer server) {
    server.expect(requestTo("http://127.0.0.1:8081/me"))
        .andRespond(withSuccess(
            "{\"id\":10001,\"name\":\"Aarav Shah\",\"email\":\"customer@nova.test\",\"role\":\"Customer\"}",
            MediaType.APPLICATION_JSON));
  }

  private void expectAudit(MockRestServiceServer server) {
    server.expect(requestTo("http://127.0.0.1:8089/internal/audit"))
        .andRespond(withSuccess("{\"recorded\":true}", MediaType.APPLICATION_JSON));
  }

  @Test
  void kycOtpForwardsToCustomerServiceAndAudits() {
    var builder = RestClient.builder();
    var server = MockRestServiceServer.bindTo(builder).build();
    var gateway = new GatewayController(builder);

    expectMe(server);
    server.expect(requestTo("http://127.0.0.1:8082/internal/kyc/otp"))
        .andExpect(header("X-Actor-Id", "10001"))
        .andExpect(content().string(containsString("9876543210")))
        .andRespond(withSuccess(
            "{\"channel\":\"mobile\",\"destination\":\"9876543210\",\"demoCode\":\"123456\","
                + "\"expiresInSeconds\":300,\"message\":\"Simulator OTP\"}",
            MediaType.APPLICATION_JSON));
    expectAudit(server);

    var result = gateway.kycOtp("token",
        Map.of("channel", "mobile", "destination", "9876543210"));
    assertEquals("123456", result.get("demoCode"));
    server.verify();
  }

  @Test
  void kycMultipartForwardsApplicationAndFilesAndAudits() {
    var builder = RestClient.builder();
    var server = MockRestServiceServer.bindTo(builder).build();
    var gateway = new GatewayController(builder);

    expectMe(server);
    server.expect(requestTo("http://127.0.0.1:8082/internal/kyc"))
        .andExpect(header("X-Actor-Id", "10001"))
        .andExpect(content().contentTypeCompatibleWith(MediaType.MULTIPART_FORM_DATA))
        .andExpect(content().string(containsString("identityProof")))
        .andExpect(content().string(containsString("aadhaar.png")))
        .andExpect(content().string(containsString("\"firstName\":\"Demo\"")))
        .andRespond(withSuccess(
            "{\"id\":7,\"kind\":\"KYC\",\"status\":\"Pending\","
                + "\"government_id_number\":\"••••9012\"}",
            MediaType.APPLICATION_JSON));
    expectAudit(server);

    byte[] png = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
    var result = gateway.kyc("token", "{\"firstName\":\"Demo\"}", null, null,
        new MockMultipartFile("identityProof", "aadhaar.png", "image/png", png),
        null, null, null);
    assertEquals("Pending", result.get("status"));
    server.verify();
  }

  /**
   * Staff state aggregation in exact state() call order: me, directory, account
   * ensure/fetch, balance, history, the six request lists, View audit, queue,
   * and (admin only) the audit list.
   */
  private Map<String, Object> staffState(String role, boolean admin) {
    var builder = RestClient.builder();
    var server = MockRestServiceServer.bindTo(builder).build();
    var gateway = new GatewayController(builder);
    long staffId = admin ? 10004 : 10003;
    String staffEmail = admin ? "admin@nova.test" : "employee@nova.test";

    server.expect(requestTo("http://127.0.0.1:8081/me"))
        .andRespond(withSuccess(
            "{\"id\":" + staffId + ",\"name\":\"Staff\",\"email\":\"" + staffEmail
                + "\",\"role\":\"" + role + "\"}", MediaType.APPLICATION_JSON));
    server.expect(requestTo("http://127.0.0.1:8081/directory"))
        .andRespond(withSuccess(
            "[{\"id\":10001,\"name\":\"Aarav Shah\",\"email\":\"customer@nova.test\","
                + "\"role\":\"Customer\"},{\"id\":10002,\"name\":\"Mira Rao\","
                + "\"email\":\"mira@nova.test\",\"role\":\"Customer\"}]",
            MediaType.APPLICATION_JSON));
    server.expect(requestTo("http://127.0.0.1:8083/internal/accounts/10001/ensure"))
        .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
    server.expect(requestTo("http://127.0.0.1:8083/internal/accounts/10001"))
        .andRespond(withSuccess(
            "{\"owner\":10001,\"kyc_status\":\"Verified\",\"frozen\":false}",
            MediaType.APPLICATION_JSON));
    server.expect(requestTo("http://127.0.0.1:8084/internal/balance/10001"))
        .andRespond(withSuccess("{\"balance\":82550}", MediaType.APPLICATION_JSON));
    server.expect(requestTo("http://127.0.0.1:8084/internal/history/10001?limit=50&offset=0"))
        .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
    server.expect(requestTo("http://127.0.0.1:8082/internal/kyc?owner=10001"))
        .andRespond(withSuccess(
            "[{\"id\":7,\"kind\":\"KYC\",\"status\":\"Pending\","
                + "\"government_id_number\":\"••••9012\",\"created\":\"2026-12-25\"}]",
            MediaType.APPLICATION_JSON));
    server.expect(requestTo("http://127.0.0.1:8085/internal/requests?owner=10001"))
        .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
    server.expect(requestTo("http://127.0.0.1:8086/internal/loans?owner=10001"))
        .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
    server.expect(requestTo("http://127.0.0.1:8087/internal/cards?owner=10001"))
        .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
    server.expect(requestTo("http://127.0.0.1:8088/internal/fixed-deposits?owner=10001"))
        .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
    server.expect(requestTo("http://127.0.0.1:8089/internal/support?owner=10001"))
        .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
    server.expect(requestTo("http://127.0.0.1:8089/internal/audit"))
        .andRespond(withSuccess("{\"recorded\":true}", MediaType.APPLICATION_JSON));
    server.expect(requestTo("http://127.0.0.1:8089/internal/queue"))
        .andRespond(withSuccess(
            "[{\"id\":7,\"kind\":\"KYC\",\"source\":\"customer\",\"status\":\"Pending\"}]",
            MediaType.APPLICATION_JSON));
    if (admin) {
      server.expect(requestTo("http://127.0.0.1:8089/internal/audit?limit=100"))
          .andRespond(withSuccess(
              "[{\"operation\":\"View\",\"outcome\":\"SUCCESS\"}]",
              MediaType.APPLICATION_JSON));
    }

    var state = gateway.state("token", 10001, 50, 0);
    server.verify();
    return state;
  }

  @Test
  void employeeStateAggregatesQueueWithoutAudit() {
    var state = staffState("Employee", false);
    assertEquals("Employee", ((Dtos.Person) state.get("me")).role());
    @SuppressWarnings("unchecked")
    var queue = (List<Map<String, Object>>) state.get("queue");
    assertEquals(1, queue.size());
    assertEquals("KYC", queue.get(0).get("kind"));
    assertFalse(state.containsKey("audit"));
  }

  @Test
  void adminStateAggregatesQueueAndAudit() {
    var state = staffState("Admin", true);
    assertEquals("Admin", ((Dtos.Person) state.get("me")).role());
    @SuppressWarnings("unchecked")
    var queue = (List<Map<String, Object>>) state.get("queue");
    assertEquals(1, queue.size());
    @SuppressWarnings("unchecked")
    var audit = (List<Map<String, Object>>) state.get("audit");
    assertEquals(1, audit.size());
    assertEquals("View", audit.get(0).get("operation"));
  }

  @Test
  void downstreamInternal401DuringStateMapsTo502NotSessionExpired() {
    var builder = RestClient.builder();
    var server = MockRestServiceServer.bindTo(builder).build();
    var gateway = new GatewayController(builder);
    server.expect(requestTo("http://127.0.0.1:8081/me"))
        .andRespond(withSuccess(
            "{\"id\":10003,\"name\":\"Riya Das\",\"email\":\"employee@nova.test\","
                + "\"role\":\"Employee\"}", MediaType.APPLICATION_JSON));
    server.expect(requestTo("http://127.0.0.1:8081/directory"))
        .andRespond(withStatus(HttpStatus.UNAUTHORIZED)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"status\":401,\"error\":\"Unauthorized\","
                + "\"message\":\"Actor required\",\"path\":\"/directory\"}"));

    var error = assertThrows(HttpClientErrorException.class,
        () -> gateway.state("token", 10001, 50, 0));
    server.verify();

    var req = new MockHttpServletRequest();
    req.setRequestURI("/api/state");
    var response = new GlobalErrorHandler().downstream(error, req);
    assertEquals(502, response.getStatusCode().value());
  }
}
