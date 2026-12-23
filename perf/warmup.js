import { sleep } from 'k6';
import { hitCriticalEndpoint, setupTokens } from './lib/scenario.js';

// Échauffement préalable à la mesure : pas de seuil, charge modérée pour initialiser JIT, pools
// JDBC et caches avant le scénario de charge bloquant.
export const options = {
  vus: Number(__ENV.WARMUP_VUS || 2),
  duration: __ENV.WARMUP_DURATION || '10s',
  thresholds: {},
};

export function setup() {
  return setupTokens();
}

export default function (tokens) {
  hitCriticalEndpoint(tokens);
  sleep(0.2);
}
