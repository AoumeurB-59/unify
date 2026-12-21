package fr.unify.identity.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

class SecurityContextCurrentSubjectAdapterTest {

  private final SecurityContextCurrentSubjectAdapter adapter =
      new SecurityContextCurrentSubjectAdapter();

  @AfterEach
  void clearContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void returnsSubjectOfAuthenticatedPrincipal() {
    SecurityContextHolder.getContext()
        .setAuthentication(
            UsernamePasswordAuthenticationToken.authenticated("subject-42", null, List.of()));

    assertThat(adapter.currentSubject()).contains("subject-42");
  }

  @Test
  void returnsEmptyWithoutAuthentication() {
    assertThat(adapter.currentSubject()).isEmpty();
  }

  @Test
  void returnsEmptyForAnonymousOrUnauthenticatedPrincipal() {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new AnonymousAuthenticationToken(
                "key", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
    assertThat(adapter.currentSubject()).isEmpty();

    SecurityContextHolder.getContext()
        .setAuthentication(UsernamePasswordAuthenticationToken.unauthenticated("subject", null));
    assertThat(adapter.currentSubject()).isEmpty();
  }
}
