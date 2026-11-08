/** Models of the reports (GET /api/reports/...). Dates are yyyy-MM-dd, amounts are in TND. */

export type SalesGranularity = 'DAY' | 'MONTH';

/** Period asked to the API: both days are included. */
export interface ReportPeriod {
  from: string;
  to: string;
}

/** One bar of the sales chart: a day (yyyy-MM-dd) or a month (yyyy-MM). */
export interface SalesPoint {
  period: string;
  invoiceCount: number;
  total: number;
}

export interface SalesReport {
  granularity: SalesGranularity;
  from: string;
  to: string;
  points: SalesPoint[];
  invoiceCount: number;
  totalSales: number;
}

/** Quantity sold of a product and its amount before tax. */
export interface ProductSales {
  productId: number;
  reference: string;
  name: string;
  quantitySold: number;
  amountHt: number;
}

/** Sales of a customer: totals of the issued invoices, taxes included. */
export interface CustomerSales {
  customerId: number;
  customerName: string;
  company: string | null;
  invoiceCount: number;
  total: number;
}

export interface StockItem {
  productId: number;
  reference: string;
  name: string;
  quantity: number;
  minimumStock: number;
}

export interface StockAlerts {
  outOfStock: StockItem[];
  lowStock: StockItem[];
}

export interface OrdersByStatus {
  counts: Record<string, number>;
  total: number;
}
