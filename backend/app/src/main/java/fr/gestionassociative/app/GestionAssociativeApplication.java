package fr.gestionassociative.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = "fr.gestionassociative")
public class GestionAssociativeApplication {

  public static void main(String[] args) {
    SpringApplication.run(GestionAssociativeApplication.class, args);
  }
}
