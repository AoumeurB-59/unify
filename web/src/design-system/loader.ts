import { DEFAULT_DESIGN_SYSTEM } from './defaults';
import { BUILT_IN_FONT_LOOKUP } from './fonts';
import { resolveDesignSystemOverride } from './resolve';
import type { DesignSystemIssue, DesignSystemLoadResult } from './types';

export const DESIGN_SYSTEM_OVERRIDE_FILE = 'design-system.json';
export const DESIGN_SYSTEM_OVERRIDE_TIMEOUT_MS = 1500;

export type FetchLike = (input: string, init?: RequestInit) => Promise<Response>;

export interface LoadDesignSystemOptions {
  url?: string;
  fetchImpl?: FetchLike;
  timeoutMs?: number;
}

export type TimedTextFetchResult =
  | { status: 'ok'; text: string }
  | { status: 'missing' }
  | { status: 'unavailable' }
  | { status: 'timeout' };

function defaultOverrideUrl(): string {
  const prefix = import.meta.env.BASE_URL.replace(/\/?$/, '/');
  return `${prefix}${DESIGN_SYSTEM_OVERRIDE_FILE}`;
}

function defaultsResult(
  status: DesignSystemLoadResult['status'],
  issues: DesignSystemIssue[] = [],
): DesignSystemLoadResult {
  return { config: DEFAULT_DESIGN_SYSTEM, status, issues };
}

function invalidResult(issues: DesignSystemIssue[]): DesignSystemLoadResult {
  return { config: DEFAULT_DESIGN_SYSTEM, status: 'invalid', issues };
}

export function parseDesignSystemOverrideJson(text: string): DesignSystemLoadResult {
  let raw: unknown;
  try {
    raw = JSON.parse(text);
  } catch {
    return invalidResult([
      {
        code: 'malformed-json',
        key: '$',
        message: 'Le fichier de surcharge du design system n’est pas un JSON valide',
      },
    ]);
  }
  const resolution = resolveDesignSystemOverride(raw, { fonts: BUILT_IN_FONT_LOOKUP });
  if (!resolution.accepted) {
    return invalidResult(resolution.issues);
  }
  return { config: resolution.config, status: 'applied', issues: [] };
}

/**
 * Lit un texte JSON borné par un délai, en annulant la requête à l'échéance. Le délai couvre la
 * requête comme la lecture complète du corps de la réponse.
 */
export async function fetchTextWithTimeout(
  fetchImpl: FetchLike,
  url: string,
  timeoutMs: number,
  timeoutMessage: string,
): Promise<TimedTextFetchResult> {
  const controller = new AbortController();
  const timeoutError = new Error(timeoutMessage);
  let timer: ReturnType<typeof setTimeout> | undefined;

  const timeoutPromise = new Promise<never>((_resolve, reject) => {
    timer = setTimeout(() => {
      reject(timeoutError);
      controller.abort();
    }, timeoutMs);
  });

  async function request(): Promise<TimedTextFetchResult> {
    const response = await fetchImpl(url, {
      signal: controller.signal,
      headers: { Accept: 'application/json' },
    });
    if (response.status === 404) {
      return { status: 'missing' };
    }
    if (!response.ok) {
      return { status: 'unavailable' };
    }
    return { status: 'ok', text: await response.text() };
  }

  try {
    return await Promise.race([request(), timeoutPromise]);
  } catch (error: unknown) {
    return { status: error === timeoutError ? 'timeout' : 'unavailable' };
  } finally {
    if (timer !== undefined) {
      clearTimeout(timer);
    }
  }
}

export async function loadDesignSystemConfig(
  options: LoadDesignSystemOptions = {},
): Promise<DesignSystemLoadResult> {
  const url = options.url ?? defaultOverrideUrl();
  const timeoutMs = options.timeoutMs ?? DESIGN_SYSTEM_OVERRIDE_TIMEOUT_MS;
  const fetchImpl: FetchLike = options.fetchImpl ?? globalThis.fetch.bind(globalThis);
  const outcome = await fetchTextWithTimeout(
    fetchImpl,
    url,
    timeoutMs,
    'Design system override timeout',
  );
  if (outcome.status === 'ok') {
    return parseDesignSystemOverrideJson(outcome.text);
  }
  return defaultsResult(outcome.status);
}
