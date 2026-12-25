package nova.account;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
@SpringBootApplication(scanBasePackages = "nova")
public class AccountApplication {
  public static void main(String[] args) { SpringApplication.run(AccountApplication.class, args); }
}
