import { DEFAULT_DESIGN_SYSTEM } from './defaults';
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
  const resolution = resolveDesignSystemOverride(raw);
  if (!resolution.accepted) {
    return invalidResult(resolution.issues);
  }
  return { config: resolution.config, status: 'applied', issues: [] };
}

async function loadOverride(
  fetchImpl: FetchLike,
  url: string,
  signal: AbortSignal,
): Promise<DesignSystemLoadResult> {
  const response = await fetchImpl(url, {
    signal,
    headers: { Accept: 'application/json' },
  });
  if (response.status === 404) {
    return defaultsResult('missing');
  }
  if (!response.ok) {
    return defaultsResult('unavailable');
  }
  const text = await response.text();
  return parseDesignSystemOverrideJson(text);
}

export async function loadDesignSystemConfig(
  options: LoadDesignSystemOptions = {},
): Promise<DesignSystemLoadResult> {
  const url = options.url ?? defaultOverrideUrl();
  const timeoutMs = options.timeoutMs ?? DESIGN_SYSTEM_OVERRIDE_TIMEOUT_MS;
  const fetchImpl: FetchLike = options.fetchImpl ?? globalThis.fetch.bind(globalThis);
  const controller = new AbortController();
  const timeoutError = new Error('Design system override timeout');
  let timer: ReturnType<typeof setTimeout> | undefined;

  const timeoutPromise = new Promise<never>((_resolve, reject) => {
    timer = setTimeout(() => {
      reject(timeoutError);
      controller.abort();
    }, timeoutMs);
  });

  try {
    return await Promise.race([loadOverride(fetchImpl, url, controller.signal), timeoutPromise]);
  } catch (error: unknown) {
    return defaultsResult(error === timeoutError ? 'timeout' : 'unavailable');
  } finally {
    if (timer !== undefined) {
      clearTimeout(timer);
    }
  }
}
