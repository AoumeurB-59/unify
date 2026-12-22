import { REGIONAL_TIME_ZONE } from '../formats/formatters';

const ISO_DATE_PATTERN = /^(\d{4})-(\d{2})-(\d{2})$/;

interface CalendarDate {
  year: number;
  month: number;
  day: number;
}

export interface AuditPeriodFilter {
  fromDate: string;
  toDate: string;
}

export interface AuditPeriodInstants {
  from?: string;
  to?: string;
}

function parseIsoDate(isoDate: string): CalendarDate {
  const match = ISO_DATE_PATTERN.exec(isoDate);
  if (match === null) {
    throw new RangeError(`Date invalide : ${isoDate}`);
  }
  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  const check = new Date(Date.UTC(year, month - 1, day));
  if (
    check.getUTCFullYear() !== year ||
    check.getUTCMonth() !== month - 1 ||
    check.getUTCDate() !== day
  ) {
    throw new RangeError(`Date invalide : ${isoDate}`);
  }
  return { year, month, day };
}

function parisOffsetMinutes(utcMilliseconds: number): number {
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone: REGIONAL_TIME_ZONE,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hourCycle: 'h23',
  }).formatToParts(new Date(utcMilliseconds));
  const values: Record<string, number> = {};
  for (const part of parts) {
    if (part.type !== 'literal') {
      values[part.type] = Number(part.value);
    }
  }
  const asUtc = Date.UTC(
    values.year ?? 1970,
    (values.month ?? 1) - 1,
    values.day ?? 1,
    values.hour ?? 0,
    values.minute ?? 0,
    values.second ?? 0,
  );
  return (asUtc - utcMilliseconds) / 60_000;
}

function parisMidnightToUtc(date: CalendarDate): Date {
  const naiveUtc = Date.UTC(date.year, date.month - 1, date.day);
  const firstOffset = parisOffsetMinutes(naiveUtc);
  const firstInstant = naiveUtc - firstOffset * 60_000;
  const secondOffset = parisOffsetMinutes(firstInstant);
  return new Date(naiveUtc - secondOffset * 60_000);
}

function nextCalendarDay(date: CalendarDate): CalendarDate {
  const next = new Date(Date.UTC(date.year, date.month - 1, date.day + 1));
  return {
    year: next.getUTCFullYear(),
    month: next.getUTCMonth() + 1,
    day: next.getUTCDate(),
  };
}

export function auditPeriodToInstants(period: AuditPeriodFilter): AuditPeriodInstants {
  const instants: AuditPeriodInstants = {};
  if (period.fromDate.length > 0) {
    instants.from = parisMidnightToUtc(parseIsoDate(period.fromDate)).toISOString();
  }
  if (period.toDate.length > 0) {
    instants.to = parisMidnightToUtc(nextCalendarDay(parseIsoDate(period.toDate))).toISOString();
  }
  return instants;
}
