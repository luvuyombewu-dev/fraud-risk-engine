package za.co.fraudrisk;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class FraudRiskEngineApplication {

    public static void main(String[] args) {
        SpringApplication.run(FraudRiskEngineApplication.class, args);
    }
}
