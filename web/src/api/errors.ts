export interface FieldErrorDetail {
  field: string;
  code: string;
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null;
}

export function parseFieldErrorDetails(value: unknown): FieldErrorDetail[] {
  if (!Array.isArray(value)) {
    return [];
  }
  const details: FieldErrorDetail[] = [];
  for (const item of value as unknown[]) {
    if (isRecord(item) && typeof item.field === 'string' && typeof item.code === 'string') {
      details.push({ field: item.field, code: item.code });
    }
  }
  return details;
}
