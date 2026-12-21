package fr.unify.app;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/** Serveur d'identité OIDC de test : découverte, clés JWKS et émission de jetons signés. */
final class TestIdentityServer implements AutoCloseable {

  static final String KEY_ID = "unify-test-key";

  private final RSAKey signingKey = generateRsaKey(KEY_ID);
  private final HttpServer server;
  private final String baseUrl;

  TestIdentityServer() {
    try {
      server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    } catch (IOException exception) {
      throw new IllegalStateException(
          "Impossible de démarrer le serveur d'identité de test", exception);
    }
    baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    server.createContext(
        "/realms/unify/.well-known/openid-configuration",
        exchange -> {
          String body =
              """
              {"issuer":"%s","jwks_uri":"%s"}
              """
                  .formatted(issuer(), jwkSetUri());
          respond(exchange, body);
        });
    server.createContext(
        "/realms/unify/protocol/openid-connect/certs",
        exchange -> {
          String body = new JWKSet(signingKey.toPublicJWK()).toString();
          respond(exchange, body);
        });
    server.start();
  }

  RSAKey signingKey() {
    return signingKey;
  }

  String issuer() {
    return baseUrl + "/realms/unify";
  }

  String jwkSetUri() {
    return issuer() + "/protocol/openid-connect/certs";
  }

  String validToken() {
    return tokenFor("unify-user");
  }

  String tokenFor(String subject) {
    try {
      return signedToken(signingKey, subject, issuer(), Instant.now().plusSeconds(300));
    } catch (JOSEException exception) {
      throw new IllegalStateException("Impossible de signer un jeton de test", exception);
    }
  }

  static String signedToken(RSAKey key, String subject, String issuer, Instant expiration)
      throws JOSEException {
    JWSHeader header =
        new JWSHeader.Builder(JWSAlgorithm.RS256)
            .keyID(key.getKeyID())
            .type(JOSEObjectType.JWT)
            .build();
    JWTClaimsSet claims =
        new JWTClaimsSet.Builder()
            .issuer(issuer)
            .subject(subject)
            .audience("account")
            .issueTime(Date.from(Instant.now().minusSeconds(10)))
            .expirationTime(Date.from(expiration))
            .jwtID(UUID.randomUUID().toString())
            .claim("preferred_username", "utilisateur@example.test")
            .claim("email", "utilisateur@example.test")
            .build();
    SignedJWT jwt = new SignedJWT(header, claims);
    jwt.sign(new RSASSASigner((RSAPrivateKey) key.toRSAPrivateKey()));
    return jwt.serialize();
  }

  static RSAKey generateRsaKey(String keyId) {
    try {
      KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
      generator.initialize(2048);
      KeyPair pair = generator.generateKeyPair();
      return new RSAKey.Builder((RSAPublicKey) pair.getPublic())
          .privateKey((RSAPrivateKey) pair.getPrivate())
          .keyID(keyId)
          .build();
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("RSA indisponible", exception);
    }
  }

  private static void respond(HttpExchange exchange, String body) throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().add("Content-Type", "application/json");
    exchange.sendResponseHeaders(200, bytes.length);
    exchange.getResponseBody().write(bytes);
    exchange.close();
  }

  @Override
  public void close() {
    server.stop(0);
  }
}
