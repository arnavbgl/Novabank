package nova.loan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
@SpringBootApplication(scanBasePackages = "nova")
public class LoanApplication {
  public static void main(String[] args) { SpringApplication.run(LoanApplication.class, args); }
}
