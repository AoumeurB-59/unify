const REGIONAL_LOCALE = 'fr-FR';
export const REGIONAL_TIME_ZONE = 'Europe/Paris';

function normalizeSpaces(value: string): string {
  return value.replace(/[\u00a0\u202f]/g, ' ');
}

export function formatDate(date: Date): string {
  return normalizeSpaces(
    new Intl.DateTimeFormat(REGIONAL_LOCALE, {
      timeZone: REGIONAL_TIME_ZONE,
      day: '2-digit',
      month: '2-digit',
      year: 'numeric',
    }).format(date),
  );
}

export function formatTime(date: Date): string {
  return normalizeSpaces(
    new Intl.DateTimeFormat(REGIONAL_LOCALE, {
      timeZone: REGIONAL_TIME_ZONE,
      hour: '2-digit',
      minute: '2-digit',
      hourCycle: 'h23',
    }).format(date),
  );
}

export function formatCurrency(amount: number): string {
  return normalizeSpaces(
    new Intl.NumberFormat(REGIONAL_LOCALE, {
      style: 'currency',
      currency: 'EUR',
    }).format(amount),
  );
}

export function formatIsoDate(isoDate: string): string {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(isoDate)) {
    return isoDate;
  }
  return `${isoDate.slice(8, 10)}/${isoDate.slice(5, 7)}/${isoDate.slice(0, 4)}`;
}

export function formatDateTime(isoDateTime: string): string {
  const date = new Date(isoDateTime);
  if (Number.isNaN(date.getTime())) {
    return isoDateTime;
  }
  return `${formatDate(date)} ${formatTime(date)}`;
}

export const REGIONAL_TIME_ZONE_LABEL = REGIONAL_TIME_ZONE;

export function formatPersonName(
  firstName: string | null | undefined,
  lastName: string | null | undefined,
): string | null {
  const first = firstName?.trim() ?? '';
  const last = lastName?.trim() ?? '';
  if (first.length > 0 && first === last) {
    return first;
  }
  const fullName = [first, last].filter((part) => part.length > 0).join(' ');
  return fullName.length > 0 ? fullName : null;
}
