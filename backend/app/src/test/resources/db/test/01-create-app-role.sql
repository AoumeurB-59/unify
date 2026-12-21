-- Rôle applicatif non superutilisateur pour les tests d'intégration du journal d'audit (ADR 0030).
-- Le mot de passe correspond à APP_TEST_PASSWORD dans les tests.
CREATE ROLE unify_app LOGIN PASSWORD 'unify-app-test-password' NOSUPERUSER;
