package fr.unify.identity.infrastructure.rest;

import static org.assertj.core.api.Assertions.assertThat;

import fr.unify.identity.application.ListDesignSystemThemesUseCase;
import fr.unify.identity.domain.DesignSystemTheme;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class DesignSystemThemeControllerTest {

  private final JsonMapper json = JsonMapper.builder().build();

  @Test
  void returnsThePublicCatalogWithConfigAsJsonObject() {
    ListDesignSystemThemesUseCase useCase =
        new ListDesignSystemThemesUseCase(
            () ->
                List.of(
                    new DesignSystemTheme(
                        "zzz",
                        "Thème importé",
                        false,
                        false,
                        """
                        {"schemaVersion": 1, "shape": {"radius": 1}}
                        """),
                    new DesignSystemTheme("papier-encre", "Papier & Encre", true, true, "{}"),
                    new DesignSystemTheme(
                        "ocean",
                        "Océan",
                        true,
                        false,
                        """
                        {"schemaVersion": 1, "shape": {"radius": 0.5}}
                        """)),
            permission -> {
              throw new AssertionError("le catalogue public ne doit exiger aucune permission");
            });
    RestTestClient client =
        RestTestClient.bindToController(new DesignSystemThemeController(useCase)).build();

    EntityExchangeResult<String> response =
        client
            .get()
            .uri("/api/v1/design-system/catalog")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();

    assertThat(response.getResponseHeaders().getFirst("Content-Type")).contains("application/json");
    JsonNode body = json.readTree(response.getResponseBody());
    assertThat(body.path("defaultThemeKey").asString()).isEqualTo("papier-encre");
    JsonNode themes = body.path("themes");
    assertThat(themes.size()).isEqualTo(3);
    assertThat(themes.get(0).path("key").asString()).isEqualTo("ocean");
    assertThat(themes.get(0).path("label").asString()).isEqualTo("Océan");
    assertThat(themes.get(0).path("builtIn").asBoolean()).isTrue();
    assertThat(themes.get(0).path("isDefault").asBoolean()).isFalse();
    assertThat(themes.get(0).path("config").isObject()).isTrue();
    assertThat(themes.get(0).path("config").path("shape").path("radius").asDouble()).isEqualTo(0.5);
    assertThat(themes.get(1).path("key").asString()).isEqualTo("papier-encre");
    assertThat(themes.get(1).path("isDefault").asBoolean()).isTrue();
    assertThat(themes.get(1).path("config").isObject()).isTrue();
    assertThat(themes.get(1).path("config").size()).isZero();
    assertThat(themes.get(2).path("key").asString()).isEqualTo("zzz");
    assertThat(themes.get(2).path("builtIn").asBoolean()).isFalse();
    assertThat(themes.get(2).path("config").path("schemaVersion").asInt()).isEqualTo(1);
  }
}
