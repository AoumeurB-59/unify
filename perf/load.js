import { sleep } from 'k6';
import { hitCriticalEndpoint, setupTokens } from './lib/scenario.js';

export const options = {
  scenarios: {
    api: {
      executor: 'constant-vus',
      vus: Number(__ENV.K6_VUS || 2),
      duration: __ENV.K6_DURATION || '20s',
      gracefulStop: '10s',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    'http_req_duration{endpoint:persons}': ['p(95)<300', 'p(99)<1000'],
    'http_req_duration{endpoint:persons-search}': ['p(95)<300', 'p(99)<1000'],
    'http_req_duration{endpoint:permission-matrix}': ['p(95)<300', 'p(99)<1000'],
    'http_req_duration{endpoint:audit-log}': ['p(95)<300', 'p(99)<1000'],
    'http_req_duration{endpoint:me}': ['p(95)<300', 'p(99)<1000'],
  },
};

export function setup() {
  return setupTokens();
}

export default function (tokens) {
  hitCriticalEndpoint(tokens);
  sleep(0.1);
}
