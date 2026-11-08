import { ReportPeriod, SalesGranularity } from '../../core/models/report.models';

const DAY_MS = 24 * 60 * 60 * 1000;
const ISO_DATE = /^\d{4}-\d{2}-\d{2}$/;

/** The daily view draws one bar per day and the monthly one one bar per month: both are bounded. */
export const MAX_DAYS = 366;
export const MAX_MONTHS = 60;

const pad = (value: number) => String(value).padStart(2, '0');

/** yyyy-MM-dd of a local date (toISOString would shift the day for a timezone ahead of UTC). */
export function toIsoDate(date: Date): string {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

/** dd/MM/yyyy of a yyyy-MM-dd string. */
export function formatIsoDate(iso: string): string {
  const [year, month, day] = iso.split('-');
  return `${day}/${month}/${year}`;
}

/** Daily view: today and the 29 days before. Monthly view: the current month and the 11 before. */
export function defaultPeriod(granularity: SalesGranularity, today: Date = new Date()): ReportPeriod {
  const to = toIsoDate(today);
  if (granularity === 'MONTH') {
    return { from: toIsoDate(new Date(today.getFullYear(), today.getMonth() - 11, 1)), to };
  }
  return { from: toIsoDate(new Date(today.getFullYear(), today.getMonth(), today.getDate() - 29)), to };
}

function parse(iso: string): { time: number; year: number; month: number } {
  const [year, month, day] = iso.split('-').map(Number);
  return { time: Date.UTC(year, month - 1, day), year, month };
}

/** The French message of the first problem of the period, or null when it can be asked to the API. */
export function validatePeriod(granularity: SalesGranularity, from: string, to: string): string | null {
  if (!ISO_DATE.test(from) || !ISO_DATE.test(to)) {
    return 'Renseignez une date de début et une date de fin.';
  }
  const start = parse(from);
  const end = parse(to);
  if (start.time > end.time) {
    return 'La date de début doit précéder la date de fin.';
  }
  if (granularity === 'DAY') {
    const days = Math.round((end.time - start.time) / DAY_MS) + 1;
    if (days > MAX_DAYS) {
      return `En vue quotidienne, la période est limitée à ${MAX_DAYS} jours.`;
    }
  } else {
    const months = (end.year * 12 + end.month) - (start.year * 12 + start.month) + 1;
    if (months > MAX_MONTHS) {
      return `En vue mensuelle, la période est limitée à ${MAX_MONTHS} mois.`;
    }
  }
  return null;
}
