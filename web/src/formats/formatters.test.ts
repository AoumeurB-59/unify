import { describe, expect, it } from 'vitest';
import {
  REGIONAL_TIME_ZONE_LABEL,
  formatCurrency,
  formatDate,
  formatDateTime,
  formatIsoDate,
  formatPersonName,
  formatTime,
} from './formatters';

describe('formats régionaux français', () => {
  it('formate la date au format JJ/MM/AAAA dans le fuseau Europe/Paris', () => {
    expect(formatDate(new Date('2026-12-21T14:05:00Z'))).toBe('21/12/2026');
    expect(REGIONAL_TIME_ZONE_LABEL).toBe('Europe/Paris');
  });

  it('change de jour à minuit heure de Paris et non en UTC', () => {
    const lateUtc = new Date('2026-12-21T23:30:00Z');

    expect(formatDate(lateUtc)).toBe('22/12/2026');
    expect(formatTime(lateUtc)).toBe('00:30');
  });

  it('formate l’heure sur 24 heures', () => {
    expect(formatTime(new Date('2026-12-21T14:05:00Z'))).toBe('15:05');
    expect(formatTime(new Date('2026-12-21T23:05:00Z'))).toBe('00:05');
  });

  it('formate les montants en euros selon la convention française', () => {
    expect(formatCurrency(1234.56)).toBe('1 234,56 €');
    expect(formatCurrency(0)).toBe('0,00 €');
  });

  it('formate une date civile ISO sans décalage de fuseau', () => {
    expect(formatIsoDate('1990-05-12')).toBe('12/05/1990');
    expect(formatIsoDate('date-invalide')).toBe('date-invalide');
  });

  it('formate un instant ISO en date et heure de Paris, sans altérer une valeur invalide', () => {
    expect(formatDateTime('2026-12-21T10:15:30Z')).toBe('21/12/2026 11:15');
    expect(formatDateTime('instant-invalide')).toBe('instant-invalide');
  });

  it('formate le prénom et le nom, sans répéter une valeur anonymisée identique', () => {
    expect(formatPersonName('Marie', 'Dupont')).toBe('Marie Dupont');
    expect(formatPersonName(' Anonymisé ', 'Anonymisé')).toBe('Anonymisé');
    expect(formatPersonName('', 'Dupont')).toBe('Dupont');
    expect(formatPersonName(null, null)).toBeNull();
    expect(formatPersonName('  ', undefined)).toBeNull();
  });
});
