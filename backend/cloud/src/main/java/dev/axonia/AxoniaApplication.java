package dev.axonia;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class AxoniaApplication {

    public static void main(String[] args) {
        SpringApplication.run(AxoniaApplication.class, args);
    }

}
