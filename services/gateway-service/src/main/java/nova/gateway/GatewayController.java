package nova.gateway;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import nova.common.ApiException;
import nova.common.Clients;
import nova.common.Dtos;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;

/**
 * API gateway: serves the Angular app, authenticates via the identity service,
 * aggregates account state across services and routes actions to the owning service.
 * Every action (success or failure) is written to the audit log.
 */
@RestController
@RequestMapping("/api")
public class GatewayController {
  private final RestClient identity;
  private final RestClient customer;
  private final RestClient account;
  private final RestClient ledger;
  private final RestClient payment;
  private final RestClient loan;
  private final RestClient card;
  private final RestClient fd;
  private final RestClient review;

  public GatewayController(RestClient.Builder builder) {
    this.identity = builder.clone().baseUrl(Clients.url("IDENTITY_URL", 8081)).build();
    this.customer = builder.clone().baseUrl(Clients.url("CUSTOMER_URL", 8082)).build();
    this.account = builder.clone().baseUrl(Clients.url("ACCOUNT_URL", 8083)).build();
    this.ledger = builder.clone().baseUrl(Clients.url("LEDGER_URL", 8084)).build();
    this.payment = builder.clone().baseUrl(Clients.url("PAYMENT_URL", 8085)).build();
    this.loan = builder.clone().baseUrl(Clients.url("LOAN_URL", 8086)).build();
    this.card = builder.clone().baseUrl(Clients.url("CARD_URL", 8087)).build();
    this.fd = builder.clone().baseUrl(Clients.url("FD_URL", 8088)).build();
    this.review = builder.clone().baseUrl(Clients.url("REVIEW_URL", 8089)).build();
  }

  @GetMapping("/health")
  Map<String, String> health() { return Map.of("service", "gateway", "status", "up"); }

  @PostMapping("/{action:login|register}")
  Map login(@PathVariable String action, @RequestBody Dtos.Login login) {
    return identity.post().uri("/" + action).body(login).retrieve().body(Map.class);
  }

  @PostMapping("/logout")
  void logout(@RequestHeader("Authorization") String key) {
    identity.post().uri("/logout").header("Authorization", key).retrieve().toBodilessEntity();
  }

  private Dtos.Person me(String key) {
    return identity.get().uri("/me").header("Authorization", key).retrieve().body(Dtos.Person.class);
  }

  private List<Map<String, Object>> fetchList(RestClient client, String uri, Dtos.Person actor) {
    List<Map<String, Object>> rows = Clients.get(client, uri, actor).retrieve()
        .body(new ParameterizedTypeReference<List<Map<String, Object>>>() {});
    return rows == null ? List.of() : rows;
  }

  @SuppressWarnings("unchecked")
  private Map<String, Object> fetchMap(RestClient client, String uri, Dtos.Person actor) {
    return Clients.get(client, uri, actor).retrieve().body(Map.class);
  }

  @GetMapping("/state")
  public Map<String, Object> state(
      @RequestHeader("Authorization") String key,
      @RequestParam(name = "id", defaultValue = "0") long id,
      @RequestParam(name = "limit", defaultValue = "50") int limit,
      @RequestParam(name = "offset", defaultValue = "0") int offset) {
    Dtos.Person me = me(key);
    Dtos.Person[] people = identity.get().uri("/directory").header("Authorization", key)
        .retrieve().body(Dtos.Person[].class);
    var selected = Arrays.stream(people)
        .filter(x -> id == 0 || x.id() == id)
        .findFirst()
        .orElseThrow(() -> ApiException.forbidden("You cannot view this customer"));
    long n = selected.id();
    var out = new HashMap<String, Object>();
    out.put("me", me);
    out.put("people", people);
    out.put("selected", selected);
    if (selected.role().equals("Customer")) {
      Clients.post(account, "/internal/accounts/" + n + "/ensure", me).retrieve().toBodilessEntity();
      out.put("account", fetchMap(account, "/internal/accounts/" + n, me));
      out.put("balance", fetchMap(ledger, "/internal/balance/" + n, me).get("balance"));
      out.put("history", fetchList(ledger,
          "/internal/history/" + n + "?limit=" + limit + "&offset=" + offset, me));
    }
    var requests = new ArrayList<Map<String, Object>>();
    requests.addAll(fetchList(customer, "/internal/kyc?owner=" + n, me));
    requests.addAll(fetchList(payment, "/internal/requests?owner=" + n, me));
    requests.addAll(fetchList(loan, "/internal/loans?owner=" + n, me));
    requests.addAll(fetchList(card, "/internal/cards?owner=" + n, me));
    requests.addAll(fetchList(fd, "/internal/fixed-deposits?owner=" + n, me));
    requests.addAll(fetchList(review, "/internal/support?owner=" + n, me));
    requests.sort(Comparator.comparing(
        (Map<String, Object> r) -> String.valueOf(r.getOrDefault("created", ""))).reversed());
    out.put("requests", requests);
    if (!me.role().equals("Customer")) {
      audit(me, "View", n, "SUCCESS", "");
      out.put("queue", fetchList(review, "/internal/queue", me));
    }
    if (me.role().equals("Admin")) {
      out.put("audit", fetchList(review, "/internal/audit?limit=100", me));
    }
    return out;
  }

  private void audit(Dtos.Person actor, String operation, long target, String outcome, String detail) {
    try {
      Clients.post(review, "/internal/audit", actor)
          .body(Clients.audit(operation, target, outcome, detail)).retrieve().toBodilessEntity();
    } catch (Exception ignored) {
      // Auditing must never break the banking operation itself.
    }
  }

  @PostMapping("/action")
  public Map<String, Object> action(
      @RequestHeader("Authorization") String key, @RequestBody Dtos.Action a) {
    Dtos.Person me = me(key);
    String kind = a.kind() == null ? "" : a.kind();
    BigDecimal amount = a.amount() == null ? BigDecimal.ZERO : a.amount();
    try {
      ApiException.check(a.detail() == null || a.detail().length() <= 250, "Invalid input");
      ApiException.check(amount.scale() <= 2 && amount.signum() >= 0
          && amount.compareTo(new BigDecimal("10000000")) <= 0, "Invalid input");
      Map<String, Object> result = route(me, a, kind);
      audit(me, kind, a.id(), "SUCCESS", "");
      return result == null ? Map.of("ok", true) : result;
    } catch (RuntimeException e) {
      audit(me, kind, a.id(), "FAILED", e.getMessage());
      throw e;
    }
  }

  /**
   * Simulator OTP for the KYC form. Forwards to customer-service, which stores
   * only a hash and verifies the code server-side on submission. The demo code
   * is returned in the response because no real SMS/email is sent.
   */
  @PostMapping("/kyc/otp")
  public Map<String, Object> kycOtp(
      @RequestHeader("Authorization") String key,
      @RequestBody(required = false) Map<String, Object> body) {
    Dtos.Person me = me(key);
    try {
      ApiException.check(body != null, "channel: must be \"mobile\" or \"email\"");
      Map<String, Object> result = post(customer, "/internal/kyc/otp", me, body);
      audit(me, "KYC OTP", me.id(), "SUCCESS", "");
      return result;
    } catch (RuntimeException e) {
      audit(me, "KYC OTP", me.id(), "FAILED", e.getMessage());
      throw e;
    }
  }

  /**
   * Full KYC application: multipart/form-data with an "application" JSON part
   * and document file parts (identityProof required, the rest optional).
   * Forwarded as multipart to customer-service; audited like /api/action.
   */
  @PostMapping(value = "/kyc", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public Map<String, Object> kyc(
      @RequestHeader("Authorization") String key,
      @RequestParam(value = "application", required = false) String application,
      @RequestParam(required = false) MultipartFile photograph,
      @RequestParam(required = false) MultipartFile panCard,
      @RequestParam(required = false) MultipartFile identityProof,
      @RequestParam(required = false) MultipartFile addressProof,
      @RequestParam(required = false) MultipartFile signature,
      @RequestParam(required = false) MultipartFile selfie) {
    Dtos.Person me = me(key);
    try {
      ApiException.check(application != null && !application.isBlank(),
          "application: the KYC application JSON part is required");
      MultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
      parts.add("application", application);
      addFilePart(parts, "photograph", photograph);
      addFilePart(parts, "panCard", panCard);
      addFilePart(parts, "identityProof", identityProof);
      addFilePart(parts, "addressProof", addressProof);
      addFilePart(parts, "signature", signature);
      addFilePart(parts, "selfie", selfie);
      @SuppressWarnings("unchecked")
      Map<String, Object> result = Clients.post(customer, "/internal/kyc", me)
          .contentType(MediaType.MULTIPART_FORM_DATA)
          .body(parts)
          .retrieve()
          .body(Map.class);
      audit(me, "KYC", me.id(), "SUCCESS", "");
      return result == null ? Map.of("ok", true) : result;
    } catch (RuntimeException e) {
      audit(me, "KYC", me.id(), "FAILED", e.getMessage());
      throw e;
    }
  }

  private void addFilePart(MultiValueMap<String, Object> parts, String name,
      MultipartFile file) {
    if (file == null || file.isEmpty()) return;
    byte[] bytes;
    try {
      bytes = file.getBytes();
    } catch (java.io.IOException e) {
      throw ApiException.badRequest(name + ": could not read the uploaded file");
    }
    String filename = file.getOriginalFilename() == null ? name : file.getOriginalFilename();
    var resource = new ByteArrayResource(bytes) {
      @Override
      public String getFilename() { return filename; }
    };
    var headers = new HttpHeaders();
    headers.setContentDisposition(
        ContentDisposition.formData().name(name).filename(filename).build());
    if (file.getContentType() != null) {
      headers.setContentType(MediaType.parseMediaType(file.getContentType()));
    }
    parts.add(name, new HttpEntity<>(resource, headers));
  }

  @SuppressWarnings("unchecked")
  private Map<String, Object> post(RestClient client, String uri, Dtos.Person actor, Object body) {
    var spec = Clients.post(client, uri, actor);
    if (body != null) spec = spec.body(body);
    return spec.retrieve().body(Map.class);
  }

  private Map<String, Object> route(Dtos.Person me, Dtos.Action a, String kind) {
    if (!me.role().equals("Customer")) {
      return switch (kind) {
        case "Toggle freeze" -> {
          if (!me.role().equals("Admin")) throw ApiException.forbidden("Admin only");
          yield post(account, "/internal/accounts/" + a.id() + "/freeze-toggle", me, null);
        }
        case "Approve", "Reject" -> {
          String type = a.detail() == null ? "" : a.detail().trim();
          ApiException.check(!type.isBlank(), "Request type required for review");
          yield post(review, "/internal/review/" + type + "/" + a.id() + "/"
              + (kind.equals("Approve") ? "approve" : "reject"), me, null);
        }
        default -> throw ApiException.badRequest("Unsupported operation");
      };
    }
    return switch (kind) {
      case "KYC" -> throw ApiException.badRequest(
          "KYC now uses the full application form: request an OTP via POST /api/kyc/otp,"
              + " then submit multipart/form-data to POST /api/kyc");
      case "Transfer" -> post(payment, "/internal/transfer", me, a);
      case "Bill payment" -> post(payment, "/internal/bill-payment", me, a);
      case "Deposit", "Withdraw" -> post(payment, "/internal/requests", me, a);
      case "Loan" -> post(loan, "/internal/loans", me, a);
      case "Accept" -> post(loan, "/internal/loans/" + a.id() + "/accept", me, null);
      case "Repay" -> post(loan, "/internal/loans/" + a.id() + "/repay", me, a);
      case "Debit card", "Credit card", "Cheque book" -> post(card, "/internal/cards", me, a);
      case "Activate" -> post(card, "/internal/cards/" + a.id() + "/activate", me, null);
      case "Block" -> post(card, "/internal/cards/" + a.id() + "/block", me, null);
      case "Fixed deposit" -> post(fd, "/internal/fixed-deposits", me, a);
      case "Redeem" -> post(fd, "/internal/fixed-deposits/" + a.id() + "/redeem", me, null);
      case "Support" -> post(review, "/internal/support", me, a);
      default -> throw ApiException.badRequest("Unsupported operation");
    };
  }
}
