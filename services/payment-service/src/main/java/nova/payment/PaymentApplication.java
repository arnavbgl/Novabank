package nova.payment;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
@SpringBootApplication(scanBasePackages = "nova")
public class PaymentApplication {
  public static void main(String[] args) { SpringApplication.run(PaymentApplication.class, args); }
}
