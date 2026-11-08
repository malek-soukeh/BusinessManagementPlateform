import { MAX_DAYS, MAX_MONTHS, defaultPeriod, formatIsoDate, toIsoDate, validatePeriod } from './report-period';

describe('report period', () => {
  describe('toIsoDate and formatIsoDate', () => {
    it('writes a local date with leading zeros', () => {
      expect(toIsoDate(new Date(2026, 0, 5))).toBe('2026-01-05');
      expect(toIsoDate(new Date(2026, 11, 31))).toBe('2026-12-31');
    });

    it('shows a yyyy-MM-dd date the French way', () => {
      expect(formatIsoDate('2026-01-05')).toBe('05/01/2026');
    });
  });

  describe('defaultPeriod', () => {
    it('is the 30 last days for the daily view', () => {
      expect(defaultPeriod('DAY', new Date(2026, 9, 31))).toEqual({ from: '2026-10-02', to: '2026-10-31' });
    });

    it('goes back over the month and the year', () => {
      expect(defaultPeriod('DAY', new Date(2026, 0, 10))).toEqual({ from: '2025-12-12', to: '2026-01-10' });
    });

    it('is the 12 last months, from the first day, for the monthly view', () => {
      expect(defaultPeriod('MONTH', new Date(2026, 9, 31))).toEqual({ from: '2025-11-01', to: '2026-10-31' });
    });

    it('is always accepted by the validation', () => {
      for (const granularity of ['DAY', 'MONTH'] as const) {
        const period = defaultPeriod(granularity, new Date(2026, 2, 1));
        expect(validatePeriod(granularity, period.from, period.to)).toBeNull();
      }
    });
  });

  describe('validatePeriod', () => {
    it('accepts a period of one day', () => {
      expect(validatePeriod('DAY', '2026-10-05', '2026-10-05')).toBeNull();
    });

    it('asks for both dates', () => {
      expect(validatePeriod('DAY', '', '2026-10-05')).toContain('date de début et une date de fin');
      expect(validatePeriod('MONTH', '2026-10-01', '')).toContain('date de début et une date de fin');
    });

    it('refuses a start after the end', () => {
      expect(validatePeriod('DAY', '2026-10-31', '2026-10-01')).toContain('doit précéder');
    });

    it('limits the daily view to a year', () => {
      expect(MAX_DAYS).toBe(366);
      expect(validatePeriod('DAY', '2026-01-01', '2027-01-01')).toBeNull();
      expect(validatePeriod('DAY', '2026-01-01', '2027-01-02')).toContain('366 jours');
    });

    it('limits the monthly view to five years', () => {
      expect(MAX_MONTHS).toBe(60);
      expect(validatePeriod('MONTH', '2021-11-01', '2026-10-31')).toBeNull();
      expect(validatePeriod('MONTH', '2021-10-01', '2026-10-31')).toContain('60 mois');
    });
  });
});
