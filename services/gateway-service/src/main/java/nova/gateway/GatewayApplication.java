package nova.gateway;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
@SpringBootApplication(scanBasePackages = "nova")
public class GatewayApplication {
  public static void main(String[] args) { SpringApplication.run(GatewayApplication.class, args); }
}
