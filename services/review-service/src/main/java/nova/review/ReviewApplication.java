package nova.review;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
@SpringBootApplication(scanBasePackages = "nova")
public class ReviewApplication {
  public static void main(String[] args) { SpringApplication.run(ReviewApplication.class, args); }
}
