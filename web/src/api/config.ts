export interface ApiConfig {
  baseUrl: string;
}

export const DEFAULT_API_BASE_URL = 'http://localhost:8080';

export type FetchLike = (input: string, init?: RequestInit) => Promise<Response>;

export function buildApiConfig(env: Pick<ImportMetaEnv, 'VITE_API_BASE_URL'>): ApiConfig {
  const raw = env.VITE_API_BASE_URL ?? DEFAULT_API_BASE_URL;
  return { baseUrl: raw.replace(/\/+$/, '') };
}

export const apiConfig: ApiConfig = buildApiConfig(import.meta.env);
