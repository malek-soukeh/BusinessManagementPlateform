import { OrderItem } from './order.models';
import { PaymentMethod, toMillimes } from './payment.models';

/** The payments a cashier holds when the customer leaves (the API refuses a bank transfer). */
export const SALE_METHODS: PaymentMethod[] = ['CASH', 'CARD', 'CHECK'];

/** Response of GET /api/sales/settings. */
export interface SaleSettings {
  /** VAT rate in percent. */
  taxRate: number;
  stampDuty: number;
  companyName: string | null;
  companyAddress: string | null;
  companyPhone: string | null;
  companyTaxNumber: string | null;
}

/** A customer to put on a sale (GET /api/sales/customers): no contact details. */
export interface SaleCustomer {
  id: number;
  name: string;
  company: string | null;
}

/** Body of POST /api/sales. */
export interface SalePayload {
  /** Chosen here for each sale: the same one sent twice is recorded once. */
  requestId: string;
  /** null: a sale without a name. */
  customerId: number | null;
  items: { productId: number; quantity: number }[];
  method: PaymentMethod;
  /** The total shown: the API refuses the sale when its own is different. */
  expectedTotal: number;
  /** Cash handed over, null for the exact amount or another method. */
  cashReceived: number | null;
}

/** A sale at the counter, with everything its receipt shows. */
export interface Sale {
  id: number;
  orderNumber: string;
  invoiceId: number;
  invoiceNumber: string;
  soldAt: string;
  cashierName: string;
  customerName: string;
  walkIn: boolean;
  items: OrderItem[];
  subtotal: number;
  taxRate: number;
  taxAmount: number;
  stampDuty: number;
  totalAmount: number;
  method: PaymentMethod | null;
  cashReceived: number | null;
  changeDue: number | null;
  /** The stock was given back and the customer refunded. */
  cancelled: boolean;
  cancelledAt: string | null;
  cancelReason: string | null;
}

export interface SaleTotals {
  subtotal: number;
  tax: number;
  stampDuty: number;
  total: number;
}

/** A price with its VAT, rounded to the millime. Only to show it: the VAT is computed on the whole sale. */
export function withTax(amount: number, taxRate: number): number {
  return Math.round(toMillimes(amount) * (10_000 + Math.round(taxRate * 100)) / 10_000) / 1000;
}

/** The totals of a sale, rounded like the API (in whole millimes, never with decimals of TND). */
export function saleTotals(
  lines: { unitPrice: number; quantity: number }[], settings: Pick<SaleSettings, 'taxRate' | 'stampDuty'>
): SaleTotals {
  const subtotal = lines.reduce((sum, line) => sum + toMillimes(line.unitPrice) * line.quantity, 0);
  const tax = Math.round(subtotal * Math.round(settings.taxRate * 100) / 10_000);
  const stampDuty = toMillimes(settings.stampDuty);
  return {
    subtotal: subtotal / 1000, tax: tax / 1000, stampDuty: stampDuty / 1000, total: (subtotal + tax + stampDuty) / 1000
  };
}

/** crypto.randomUUID only exists on https and localhost; a till may open the app by its local address. */
export function newRequestId(): string {
  const bytes = crypto.getRandomValues(new Uint8Array(16));
  bytes[6] = (bytes[6] & 0x0f) | 0x40;
  bytes[8] = (bytes[8] & 0x3f) | 0x80;
  const hex = Array.from(bytes, byte => byte.toString(16).padStart(2, '0')).join('');
  return [hex.slice(0, 8), hex.slice(8, 12), hex.slice(12, 16), hex.slice(16, 20), hex.slice(20)].join('-');
}
