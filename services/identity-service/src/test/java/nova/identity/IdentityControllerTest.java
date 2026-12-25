package nova.identity;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.UUID;
import nova.common.Dtos;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:identity-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
    "nova.demo.enabled=true"})
@AutoConfigureMockMvc
class IdentityControllerTest {
  @Autowired MockMvc mvc;

  @Test
  void demoCustomerCanLoginAndFetchProfile() throws Exception {
    String body = mvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"customer@nova.test\",\"password\":\"DemoBank42!\"}"))
        .andExpect(status().isOk())
        .andReturn().getResponse().getContentAsString();
    String token = body.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
    mvc.perform(get("/me").header("Authorization", token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.role").value("Customer"))
        .andExpect(jsonPath("$.id").value(10001));
  }

  @Test
  void wrongPasswordAndUnknownUserBothRejected() throws Exception {
    mvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"customer@nova.test\",\"password\":\"WrongPass42!\"}"))
        .andExpect(status().isUnauthorized());
    mvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"nobody@nova.test\",\"password\":\"DemoBank42!\"}"))
        .andExpect(status().isUnauthorized());
  }

  private String loginToken(String email) throws Exception {
    String body = mvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"" + email + "\",\"password\":\"DemoBank42!\"}"))
        .andExpect(status().isOk())
        .andReturn().getResponse().getContentAsString();
    return body.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
  }

  @Test
  void demoEmployeeCanLoginAndDirectoryShowsCustomersOnly() throws Exception {
    String token = loginToken("employee@nova.test");
    mvc.perform(get("/me").header("Authorization", token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.role").value("Employee"))
        .andExpect(jsonPath("$.email").value("employee@nova.test"));
    mvc.perform(get("/directory").header("Authorization", token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[*].role", everyItem(is("Customer"))))
        .andExpect(jsonPath("$[*].email", hasItem("customer@nova.test")))
        .andExpect(jsonPath("$[*].email", not(hasItem("employee@nova.test"))))
        .andExpect(jsonPath("$[*].email", not(hasItem("admin@nova.test"))));
  }

  @Test
  void demoAdminCanLoginAndDirectoryShowsEveryone() throws Exception {
    String token = loginToken("admin@nova.test");
    mvc.perform(get("/me").header("Authorization", token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.role").value("Admin"))
        .andExpect(jsonPath("$.email").value("admin@nova.test"));
    mvc.perform(get("/directory").header("Authorization", token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[*].email", hasItems(
            "customer@nova.test", "mira@nova.test", "employee@nova.test", "admin@nova.test")));
  }

  @Test
  void missingStaffAccountsAreSeededIntoExistingDatabase() {
    // Partial DB: a customer registered, but employee/admin were never seeded.
    var ds = new DriverManagerDataSource(
        "jdbc:h2:mem:identity-partial-" + UUID.randomUUID()
            + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
    var db = new JdbcTemplate(ds);
    var controller = new IdentityController(db, new LoginRateLimiter());
    controller.demoEnabled = true;
    controller.run();
    db.update("delete from people where email in ('employee@nova.test','admin@nova.test')");
    // Existing customer keeps a changed password across the re-seed.
    var encoder = new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder();
    db.update("update people set hash=? where email='customer@nova.test'",
        encoder.encode("ChangedPass42!"));

    controller.run();

    var req = new MockHttpServletRequest();
    req.setRemoteAddr("127.0.0.1");
    String employeeToken = controller.login("login",
        new Dtos.Login("employee@nova.test", "DemoBank42!", null), req).get("token");
    assertEquals("Employee", controller.me(employeeToken).role());
    String adminToken = controller.login("login",
        new Dtos.Login("admin@nova.test", "DemoBank42!", null), req).get("token");
    assertEquals("Admin", controller.me(adminToken).role());
    // Re-seeding did not overwrite the existing customer's changed password.
    String customerToken = controller.login("login",
        new Dtos.Login("customer@nova.test", "ChangedPass42!", null), req).get("token");
    assertEquals("Customer", controller.me(customerToken).role());
    assertEquals(4, db.queryForObject("select count(*) from people", Integer.class));
  }

  @Test
  void customerDirectoryOnlyContainsSelf() throws Exception {
    String body = mvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"mira@nova.test\",\"password\":\"DemoBank42!\"}"))
        .andExpect(status().isOk())
        .andReturn().getResponse().getContentAsString();
    String token = body.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
    mvc.perform(get("/directory").header("Authorization", token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].email").value("mira@nova.test"));
  }
}
