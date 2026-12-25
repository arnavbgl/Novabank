package nova.customer;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import nova.common.ApiException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;

class KycControllerTest {
  static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3};
  static final byte[] JPG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3};
  static final byte[] PDF = "%PDF-1.4 fictional".getBytes();

  @TempDir Path documentsDir;

  JdbcTemplate db;
  MockRestServiceServer server;
  CustomerController controller;
  final ObjectMapper json = new ObjectMapper();

  @BeforeEach
  void setUp() {
    System.setProperty("nova.kyc.documents.dir", documentsDir.toString());
    var ds = new DriverManagerDataSource(
        "jdbc:h2:mem:kyc-" + UUID.randomUUID()
            + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "sa", "");
    db = new JdbcTemplate(ds);
    var builder = RestClient.builder();
    server = MockRestServiceServer.bindTo(builder).build();
    controller = new CustomerController(db, builder);
    controller.run();
  }

  @AfterEach
  void tearDown() {
    System.clearProperty("nova.kyc.documents.dir");
  }

  static MockHttpServletRequest request(long id, String role) {
    var req = new MockHttpServletRequest();
    req.addHeader("X-Internal-Key", "nova-internal-demo");
    req.addHeader("X-Actor-Id", String.valueOf(id));
    req.addHeader("X-Actor-Role", role);
    req.addHeader("X-Actor-Name", "Demo Customer");
    req.addHeader("X-Actor-Email", "customer@nova.test");
    return req;
  }

  static Map<String, Object> validApplication() {
    var app = new LinkedHashMap<String, Object>();
    app.put("firstName", "Demo");
    app.put("middleName", "Kumar");
    app.put("lastName", "Customer");
    app.put("dateOfBirth", "1990-05-17");
    app.put("gender", "Male");
    app.put("fatherOrSpouseName", "Father Customer");
    app.put("motherName", "Mother Customer");
    app.put("maritalStatus", "Single");
    app.put("nationality", "Indian");
    app.put("residentialStatus", "Resident");
    app.put("mobile", "9876543210");
    app.put("email", "demo@nova.test");
    app.put("mobileOtp", "123456");
    app.put("panNumber", "ABCDE1234F");
    app.put("form60", false);
    app.put("identityDocumentType", "Aadhaar");
    app.put("identityDocumentNumber", "123456789012");
    app.put("houseFlatNumber", "Flat 4B");
    app.put("buildingStreet", "123 Fictional Street");
    app.put("locality", "Demo Nagar");
    app.put("city", "Bengaluru");
    app.put("district", "Bengaluru Urban");
    app.put("state", "Karnataka");
    app.put("country", "India");
    app.put("pinCode", "560001");
    app.put("permanentSameAsCurrent", true);
    app.put("occupation", "Software Engineer");
    app.put("employmentType", "Salaried");
    app.put("employerName", "Fictional Tech Pvt Ltd");
    app.put("annualIncomeRange", "10-25 lakh");
    app.put("sourceOfIncome", "Salary");
    app.put("taxResidency", "India");
    app.put("politicallyExposed", false);
    app.put("declarationAccepted", true);
    app.put("consentAccepted", true);
    app.put("privacyAccepted", true);
    app.put("signatureName", "Demo Kumar Customer");
    app.put("declarationPlace", "Bengaluru");
    app.put("declarationDate", LocalDate.now().toString());
    app.put("initialDeposit", 5000);
    return app;
  }

  String toJson(Map<String, Object> app) throws Exception {
    return json.writeValueAsString(app);
  }

  void requestMobileOtp() {
    var result = controller.requestOtp(
        new CustomerController.OtpRequest("mobile", "9876543210"), request(10001, "Customer"));
    assertEquals("123456", result.get("demoCode"));
    assertEquals(300, result.get("expiresInSeconds"));
    assertTrue(String.valueOf(result.get("message")).contains("Simulator OTP"));
  }

  void expectAccountPending() {
    server.expect(requestTo("http://127.0.0.1:8083/internal/accounts/10001/ensure"))
        .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
    server.expect(requestTo("http://127.0.0.1:8083/internal/accounts/10001/kyc-status"))
        .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
  }

  static MockMultipartFile identityPng() {
    return new MockMultipartFile("identityProof", "aadhaar.png", "image/png", PNG);
  }

  Map<String, Object> submit(Map<String, Object> app, MultipartFile identity) throws Exception {
    return controller.submit(toJson(app), null, null, identity, null, null, null,
        request(10001, "Customer"));
  }

  @Test
  void validFullApplicationPassesAndMasksSensitiveNumbers() throws Exception {
    requestMobileOtp();
    expectAccountPending();
    var app = validApplication();
    app.remove("signatureName"); // signature image uploaded instead of typed name
    var result = controller.submit(toJson(app),
        new MockMultipartFile("photograph", "photo.jpg", "image/jpeg", JPG),
        new MockMultipartFile("panCard", "pan.pdf", "application/pdf", PDF),
        identityPng(),
        null,
        new MockMultipartFile("signature", "sign.png", "image/png", PNG),
        null,
        request(10001, "Customer"));

    assertEquals("Pending", result.get("status"));
    assertEquals("Demo", result.get("first_name"));
    assertEquals("Customer", result.get("last_name"));
    assertEquals("••••9012", result.get("government_id_number"));
    assertEquals("••••234F", result.get("pan_number"));
    assertEquals("••••••3210", result.get("mobile"));
    assertEquals("Bengaluru", result.get("city"));
    assertTrue(String.valueOf(result.get("address")).contains("560001"));
    String rendered = result.toString();
    assertFalse(rendered.contains("123456789012"), rendered);
    assertFalse(rendered.contains("ABCDE1234F"), rendered);
    assertFalse(rendered.contains("9876543210"), rendered);

    @SuppressWarnings("unchecked")
    var documents = (List<Map<String, Object>>) result.get("documents");
    assertEquals(4, documents.size());
    assertTrue(documents.stream().anyMatch(d -> d.get("type").equals("identityProof")
        && d.get("fileName").equals("aadhaar.png")
        && d.get("contentType").equals("image/png")));

    // Stored under generated UUID names, never the original name/path.
    try (var files = Files.list(documentsDir.resolve("10001"))) {
      var names = files.map(p -> p.getFileName().toString()).toList();
      assertEquals(4, names.size());
      assertTrue(names.stream().noneMatch(n -> n.contains("aadhaar")), names.toString());
      assertTrue(names.stream().allMatch(n -> n.matches("[0-9a-f-]{36}\\.(png|jpg|pdf)")),
          names.toString());
    }
    // Only hashes + last4 in the database.
    var row = db.queryForMap("select * from kyc_requests");
    assertEquals(64, String.valueOf(row.get("government_id_hash")).length());
    assertEquals(64, String.valueOf(row.get("pan_hash")).length());
    assertFalse(row.toString().contains("123456789012"));
    assertFalse(row.toString().contains("ABCDE1234F"));
    server.verify();
  }

  @Test
  void staffQueueViewIsMaskedToo() throws Exception {
    requestMobileOtp();
    expectAccountPending();
    submit(validApplication(), identityPng());
    var queue = controller.queue(request(10003, "Employee"));
    assertEquals(1, queue.size());
    assertEquals("••••9012", queue.get(0).get("government_id_number"));
    assertEquals("••••••3210", queue.get(0).get("mobile"));
    assertFalse(queue.toString().contains("123456789012"));
    assertFalse(queue.toString().contains("9876543210"));
    server.verify();
  }

  private void assertRejected(Map<String, Object> app, MultipartFile identity,
      String messagePart) throws Exception {
    var error = assertThrows(ApiException.class, () -> submit(app, identity));
    assertTrue(error.getMessage().contains(messagePart),
        error.getMessage() + " should mention " + messagePart);
  }

  @Test
  void underageApplicantRejected() throws Exception {
    var app = validApplication();
    app.put("dateOfBirth", LocalDate.now().minusYears(17).toString());
    assertRejected(app, identityPng(), "dateOfBirth");
    app.put("dateOfBirth", LocalDate.now().plusDays(1).toString());
    assertRejected(app, identityPng(), "dateOfBirth");
  }

  @Test
  void badPanAadhaarPinAndMobileRejected() throws Exception {
    var app = validApplication();
    app.put("panNumber", "ABC1234F");
    assertRejected(app, identityPng(), "panNumber");

    app = validApplication();
    app.put("identityDocumentNumber", "12345678901"); // 11 digits
    assertRejected(app, identityPng(), "identityDocumentNumber");

    app = validApplication();
    app.put("pinCode", "060001");
    assertRejected(app, identityPng(), "pinCode");

    app = validApplication();
    app.put("mobile", "1234567890");
    assertRejected(app, identityPng(), "mobile");

    app = validApplication();
    app.put("state", "Nowhere");
    assertRejected(app, identityPng(), "state");
  }

  @Test
  void expiredDocumentAndMissingConsentRejected() throws Exception {
    var app = validApplication();
    app.put("identityDocumentType", "Passport");
    app.put("identityDocumentNumber", "A1234567");
    app.put("documentExpiryDate", LocalDate.now().minusDays(1).toString());
    assertRejected(app, identityPng(), "documentExpiryDate");

    app = validApplication();
    app.put("consentAccepted", false);
    assertRejected(app, identityPng(), "consentAccepted");

    app = validApplication();
    app.remove("declarationAccepted");
    assertRejected(app, identityPng(), "declarationAccepted");
  }

  @Test
  void permanentAddressEmployerAndSignatureRulesEnforced() throws Exception {
    var app = validApplication();
    app.put("permanentSameAsCurrent", false);
    assertRejected(app, identityPng(), "permanentAddress");

    app = validApplication();
    app.remove("employerName");
    assertRejected(app, identityPng(), "employerName");

    app = validApplication();
    app.remove("signatureName");
    assertRejected(app, identityPng(), "signatureName");

    app = validApplication();
    app.remove("panNumber"); // no PAN and no Form 60
    assertRejected(app, identityPng(), "panNumber");
  }

  @Test
  void missingIdentityProofRejected() throws Exception {
    assertRejected(validApplication(), null, "identityProof");
    assertRejected(validApplication(),
        new MockMultipartFile("identityProof", "empty.png", "image/png", new byte[0]),
        "identityProof");
  }

  @Test
  void oversizedAndWrongTypeUploadsRejected() throws Exception {
    byte[] big = new byte[(int) CustomerController.MAX_FILE_BYTES + 1];
    System.arraycopy(PNG, 0, big, 0, PNG.length);
    assertRejected(validApplication(),
        new MockMultipartFile("identityProof", "big.png", "image/png", big), "5 MB");

    // Text masquerading as a PNG: magic bytes do not match.
    assertRejected(validApplication(),
        new MockMultipartFile("identityProof", "fake.png", "image/png",
            "not an image".getBytes()),
        "identityProof");

    // Extension/content-type mismatch.
    assertRejected(validApplication(),
        new MockMultipartFile("identityProof", "doc.pdf", "image/png", PNG), "identityProof");

    // Photograph must be an image, not a PDF.
    var error = assertThrows(ApiException.class, () -> controller.submit(
        toJson(validApplication()),
        new MockMultipartFile("photograph", "photo.pdf", "application/pdf", PDF),
        null, identityPng(), null, null, null, request(10001, "Customer")));
    assertTrue(error.getMessage().contains("photograph"), error.getMessage());
  }

  @Test
  void otpMustBeRequestedAndCorrect() throws Exception {
    // No OTP requested yet.
    assertRejected(validApplication(), identityPng(), "mobileOtp");

    requestMobileOtp();
    var app = validApplication();
    app.put("mobileOtp", "000000");
    assertRejected(app, identityPng(), "mobileOtp");

    // Correct code still works after one wrong attempt.
    expectAccountPending();
    assertEquals("Pending", submit(validApplication(), identityPng()).get("status"));
    server.verify();
  }

  @Test
  void otpIsSingleUse() throws Exception {
    requestMobileOtp();
    expectAccountPending();
    submit(validApplication(), identityPng());
    // Replaying the same code is rejected.
    assertRejected(validApplication(), identityPng(), "mobileOtp");
    server.verify();
  }

  @Test
  void expiredOtpRejected() throws Exception {
    requestMobileOtp();
    db.update("update kyc_otps set expires_at = timestampadd(minute, -1, current_timestamp)");
    assertRejected(validApplication(), identityPng(), "expired");
  }

  @Test
  void tooManyWrongOtpAttemptsLockTheCode() throws Exception {
    requestMobileOtp();
    var app = validApplication();
    app.put("mobileOtp", "000000");
    for (int i = 0; i < CustomerController.OTP_MAX_ATTEMPTS; i++) {
      assertRejected(app, identityPng(), "mobileOtp");
    }
    assertRejected(validApplication(), identityPng(), "too many");
  }

  @Test
  void emailOtpVerifiedWhenProvided() throws Exception {
    requestMobileOtp();
    controller.requestOtp(new CustomerController.OtpRequest("email", "demo@nova.test"),
        request(10001, "Customer"));
    var app = validApplication();
    app.put("emailOtp", "000000");
    assertRejected(app, identityPng(), "emailOtp");
    // Mobile OTP was not consumed by the failed email check.
    app.put("emailOtp", "123456");
    expectAccountPending();
    assertEquals("Pending", submit(app, identityPng()).get("status"));
    server.verify();
  }

  @Test
  void otpDestinationValidated() {
    assertThrows(ApiException.class, () -> controller.requestOtp(
        new CustomerController.OtpRequest("mobile", "12345"), request(10001, "Customer")));
    assertThrows(ApiException.class, () -> controller.requestOtp(
        new CustomerController.OtpRequest("email", "not-an-email"), request(10001, "Customer")));
    assertThrows(ApiException.class, () -> controller.requestOtp(
        new CustomerController.OtpRequest("sms", "9876543210"), request(10001, "Customer")));
  }
}
