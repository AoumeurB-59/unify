import http from 'k6/http';
import { check } from 'k6';
import { login } from './oidc.js';

export const API_URL = __ENV.API_URL || 'http://backend:8080';
export const MEMBER_EMAIL = __ENV.PERF_MEMBER_EMAIL || 'perf.eleve@example.test';
export const ADMIN_EMAIL = __ENV.PERF_ADMIN_EMAIL || 'perf.admin@example.test';
export const PASSWORD = __ENV.PERF_PASSWORD || 'Phrase-de-passe-Unify-2026!';

export function setupTokens() {
  return {
    adminToken: login(ADMIN_EMAIL, PASSWORD),
    memberToken: login(MEMBER_EMAIL, PASSWORD),
  };
}

function headers(token) {
  return {
    headers: {
      Authorization: `Bearer ${token}`,
      Accept: 'application/json',
    },
  };
}

function get(url, token, endpoint, expectedStatus = 200) {
  const response = http.get(url, {
    ...headers(token),
    tags: { endpoint: endpoint },
  });
  check(response, {
    [`${endpoint} ${expectedStatus}`]: (result) => result.status === expectedStatus,
  });
  return response;
}

/** Exécute un appel représentatif des parcours critiques du lot 1 (ADR 0026). */
export function hitCriticalEndpoint(tokens) {
  const choice = Math.random();
  if (choice < 0.3) {
    const page = Math.floor(Math.random() * 250);
    return get(
      `${API_URL}/api/v1/persons?page=${page}&size=20`,
      tokens.adminToken,
      'persons',
    );
  }
  if (choice < 0.5) {
    const terms = ['Perf', 'Perf00042', 'perf.person.1', 'Personne01234'];
    const search = terms[Math.floor(Math.random() * terms.length)];
    return get(
      `${API_URL}/api/v1/persons?page=0&size=20&search=${encodeURIComponent(search)}`,
      tokens.adminToken,
      'persons-search',
    );
  }
  if (choice < 0.65) {
    return get(`${API_URL}/api/v1/permission-matrix`, tokens.adminToken, 'permission-matrix');
  }
  if (choice < 0.8) {
    return get(`${API_URL}/api/v1/audit-log?page=0&size=20`, tokens.adminToken, 'audit-log');
  }
  return get(`${API_URL}/api/v1/me`, tokens.memberToken, 'me');
}
