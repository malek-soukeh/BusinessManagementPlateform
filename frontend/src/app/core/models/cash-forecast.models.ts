/**
 * Cash forecast (GET /api/reports/cash-forecast). The expected date of an unpaid invoice is its due date
 * plus the usual delay of its customer. Dates are yyyy-MM-dd.
 */
export interface CashForecast {
  today: string;
  /** Sunday of the last week of the forecast. */
  horizonEnd: string;
  weeks: number;
  /** Already late on the expected date: uncertain. */
  overdueAmount: number;
  overdueCount: number;
  thisWeekAmount: number;
  next30DaysAmount: number;
  /** Expected over the whole forecast, overdue left out. */
  horizonAmount: number;
  laterAmount: number;
  collectedThisMonth: number;
  /** One per week, Monday to Sunday, from the current one. */
  weekly: ForecastWeek[];
  /** Overdue first, then by expected date. */
  payments: ExpectedPayment[];
}

export interface ForecastWeek {
  start: string;
  end: string;
  amount: number;
  count: number;
}

export interface ExpectedPayment {
  invoiceId: number;
  invoiceNumber: string;
  customerId: number;
  customerName: string;
  remaining: number;
  dueDate: string;
  expectedDate: string;
  /** Usual delay of the customer, in days, added to the due date. */
  customerDelayDays: number;
  overdue: boolean;
}

/** The lengths offered on the page, in weeks (the API accepts 4 to 26). */
export const FORECAST_LENGTHS: { weeks: number; label: string }[] = [
  { weeks: 4, label: '4 semaines' },
  { weeks: 13, label: '3 mois' },
  { weeks: 26, label: '6 mois' }
];
