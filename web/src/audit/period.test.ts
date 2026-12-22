import { describe, expect, it } from 'vitest';
import { auditPeriodToInstants } from './period';

describe('auditPeriodToInstants', () => {
  it('convertit des dates françaises en instants UTC aux bornes de la journée de Paris', () => {
    expect(auditPeriodToInstants({ fromDate: '2026-12-21', toDate: '2026-12-22' })).toEqual({
      from: '2026-12-20T23:00:00.000Z',
      to: '2026-12-22T23:00:00.000Z',
    });
  });

  it('tient compte de l’heure d’été de Paris', () => {
    expect(auditPeriodToInstants({ fromDate: '2026-07-01', toDate: '2026-07-01' })).toEqual({
      from: '2026-06-30T22:00:00.000Z',
      to: '2026-07-01T22:00:00.000Z',
    });
  });

  it('omet les bornes absentes ou vides', () => {
    expect(auditPeriodToInstants({ fromDate: '', toDate: '' })).toEqual({});
    expect(auditPeriodToInstants({ fromDate: '2026-12-21', toDate: '' })).toEqual({
      from: '2026-12-20T23:00:00.000Z',
    });
    expect(auditPeriodToInstants({ fromDate: '', toDate: '2026-12-21' })).toEqual({
      to: '2026-12-21T23:00:00.000Z',
    });
  });

  it('rejette une date mal formée', () => {
    expect(() => auditPeriodToInstants({ fromDate: '21/12/2026', toDate: '' })).toThrow(RangeError);
    expect(() => auditPeriodToInstants({ fromDate: '2026-02-30', toDate: '' })).toThrow(RangeError);
  });
});
