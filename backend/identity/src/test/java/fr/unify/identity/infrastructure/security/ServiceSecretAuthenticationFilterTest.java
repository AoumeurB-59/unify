package fr.unify.identity.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.ServletException;
import java.io.IOException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

class ServiceSecretAuthenticationFilterTest {

  @AfterEach
  void clearContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void authenticatesCallWithValidServiceSecret() throws ServletException, IOException {
    MockFilterChain chain = new MockFilterChain();
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader(ServiceSecretAuthenticationFilter.HEADER, "s3cr3t");
    ServiceSecretAuthenticationFilter filter = new ServiceSecretAuthenticationFilter("s3cr3t");

    filter.doFilter(request, new MockHttpServletResponse(), chain);

    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    assertThat(authentication).isNotNull();
    assertThat(authentication.isAuthenticated()).isTrue();
    assertThat(authentication.getName()).isEqualTo("keycloak-spi");
    assertThat(authentication.getAuthorities())
        .extracting(authority -> authority.getAuthority())
        .containsExactly("ROLE_SERVICE");
    assertThat(chain.getRequest()).isSameAs(request);
  }

  @Test
  void refusesMissingWrongOrUnconfiguredSecret() throws ServletException, IOException {
    assertNotAuthenticated(new ServiceSecretAuthenticationFilter("s3cr3t"), null);
    assertNotAuthenticated(new ServiceSecretAuthenticationFilter("s3cr3t"), "mauvais");
    assertNotAuthenticated(new ServiceSecretAuthenticationFilter(null), "s3cr3t");
    assertNotAuthenticated(new ServiceSecretAuthenticationFilter("  "), "s3cr3t");
  }

  private static void assertNotAuthenticated(
      ServiceSecretAuthenticationFilter filter, String provided)
      throws ServletException, IOException {
    SecurityContextHolder.clearContext();
    MockHttpServletRequest request = new MockHttpServletRequest();
    if (provided != null) {
      request.addHeader(ServiceSecretAuthenticationFilter.HEADER, provided);
    }
    MockFilterChain chain = new MockFilterChain();

    filter.doFilter(request, new MockHttpServletResponse(), chain);

    assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    assertThat(chain.getRequest()).isSameAs(request);
  }
}
