package fr.unify.app;

import java.nio.file.Files;
import java.nio.file.Path;

final class TestRepository {

  private TestRepository() {}

  static Path root() {
    Path current = Path.of("").toAbsolutePath();
    while (current != null) {
      if (Files.exists(current.resolve("infra/keycloak/realm-unify.json"))) {
        return current;
      }
      current = current.getParent();
    }
    throw new IllegalStateException(
        "Racine du dépôt introuvable depuis " + Path.of("").toAbsolutePath());
  }
}
