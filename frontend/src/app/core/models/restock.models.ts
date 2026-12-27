/** CRITICAL: out of stock, or out before the supplier can deliver; SOON: under the minimum or out soon after. */
export type RestockUrgency = 'CRITICAL' | 'SOON';

export const RESTOCK_URGENCY_LABELS: Record<RestockUrgency, string> = {
  CRITICAL: 'Urgent',
  SOON: 'Bientôt'
};

export const RESTOCK_URGENCY_TONES: Record<RestockUrgency, string> = {
  CRITICAL: 'danger',
  SOON: 'warning'
};

/** Response of GET /api/reports/restock: the products to order, the most urgent first. */
export interface RestockReport {
  /** Days of sales observed. */
  periodDays: number;
  /** Days the supplier needs to deliver. */
  leadDays: number;
  /** Days of sales the suggested order covers. */
  coverageDays: number;
  criticalCount: number;
  soonCount: number;
  totalEstimatedCost: number;
  items: RestockItem[];
}

export interface RestockItem {
  productId: number;
  reference: string;
  name: string;
  categoryName: string | null;
  quantity: number;
  /** Units promised to pending orders, taken at confirmation. */
  pendingQuantity: number;
  /** Stock minus the pending orders. */
  available: number;
  /** Ordered from the suppliers and not received yet: counted in the days left and the suggestion (D55). */
  incomingQuantity: number;
  minimumStock: number;
  soldUnits: number;
  averageDailySales: number;
  /** Null when the product does not sell. */
  daysLeft: number | null;
  stockoutDate: string | null;
  urgency: RestockUrgency;
  suggestedQuantity: number;
  purchasePrice: number;
  estimatedCost: number;
}

/** The periods of sales offered on the page, in days (the API accepts 30 to 365). */
export const RESTOCK_PERIODS: { days: number; label: string }[] = [
  { days: 30, label: '30 jours' },
  { days: 90, label: '3 mois' },
  { days: 180, label: '6 mois' }
];

/** The list as a CSV file to send to a supplier (semicolons and decimal commas, as Excel expects in French). */
export function restockCsv(items: RestockItem[]): string {
  const cell = (value: string) => (/[;"\n]/.test(value) ? `"${value.replace(/"/g, '""')}"` : value);
  const amount = (value: number) => value.toFixed(3).replace('.', ',');
  const lines = ['Référence;Désignation;Quantité à commander;Prix d\'achat HT;Coût estimé HT;Urgence'];
  for (const item of items) {
    lines.push([
      cell(item.reference), cell(item.name), String(item.suggestedQuantity), amount(item.purchasePrice),
      amount(item.estimatedCost), RESTOCK_URGENCY_LABELS[item.urgency]
    ].join(';'));
  }
  return lines.join('\r\n');
}
