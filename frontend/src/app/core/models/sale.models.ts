import { PaymentMethod, toMillimes } from './payment.models';
import { VatLine, vatBreakdown } from './vat.models';

/** The payments a cashier holds when the customer leaves (the API refuses a bank transfer). */
export const SALE_METHODS: PaymentMethod[] = ['CASH', 'CARD', 'CHECK'];

/** At most this many ways of paying one sale. */
export const MAX_TENDERS = 3;

/** Response of GET /api/sales/settings. */
export interface SaleSettings {
  /** VAT rate of a product without one (the default rate of new products). */
  taxRate: number;
  stampDuty: number;
  /** Highest discount the connected user may give, in percent (a cashier is capped, a manager is not). */
  maxDiscountRate: number;
  companyName: string | null;
  companyAddress: string | null;
  companyPhone: string | null;
  companyTaxNumber: string | null;
}

/** A tab of the cash register (GET /api/sales/categories). */
export interface SaleCategory {
  id: number;
  name: string;
}

/** A customer to put on a sale (GET /api/sales/customers): no contact details. */
export interface SaleCustomer {
  id: number;
  name: string;
  company: string | null;
}

/** A part of the payment: the parts add up to the total. */
export interface SaleTender {
  method: PaymentMethod;
  amount: number;
  /** Cash handed over for this part, at least its amount; null for another method. */
  cashReceived: number | null;
}

/** Body of POST /api/sales. */
export interface SalePayload {
  /** Chosen here for each sale: the same one sent twice is recorded once. */
  requestId: string;
  /** null: a sale without a name. */
  customerId: number | null;
  items: { productId: number; quantity: number; discountRate: number | null }[];
  /** Percent off the whole ticket, before tax; null for none. */
  discountRate: number | null;
  tenders: SaleTender[];
  /** The total shown: the API refuses the sale when its own is different. */
  expectedTotal: number;
}

/** A line of the receipt: the unit price is the one charged, after the discount. */
export interface SaleItem {
  productId: number;
  productReference: string;
  productName: string;
  quantity: number;
  unitPrice: number;
  discountRate: number;
  subtotal: number;
  taxRate?: number;
}

export interface SalePayment {
  method: PaymentMethod;
  amount: number;
  cashReceived: number | null;
  changeDue: number | null;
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
  items: SaleItem[];
  subtotal: number;
  /** Before tax, on the whole ticket. */
  discount: number;
  /** null when the lines have several rates. */
  taxRate: number | null;
  taxes?: VatLine[];
  taxAmount: number;
  stampDuty: number;
  totalAmount: number;
  /** Empty when there was nothing to pay. */
  payments: SalePayment[];
  changeDue: number | null;
  /** The stock was given back and the customer refunded. */
  cancelled: boolean;
  cancelledAt: string | null;
  cancelReason: string | null;
  /** The manager who agreed to the cancellation (D54). */
  cancelApprovedBy: string | null;
}

/** A manager who can agree, with his PIN, to cancel a sale at the counter (D54). */
export interface SaleApprover {
  id: number;
  name: string;
}

/** A manager cancels alone; a cashier adds the manager who agrees and his PIN. */
export interface CancelSalePayload {
  reason: string;
  approverId: number | null;
  approverPin: string | null;
}

export interface CashierDay {
  cashierId: number;
  cashierName: string;
  salesCount: number;
  cancelledCount: number;
  totalAmount: number;
}

/** The sales of a day (D54): his own for a cashier, by cashier for the management. */
export interface DaySales {
  date: string;
  /** Not cancelled. */
  salesCount: number;
  cancelledCount: number;
  /** The cash that must be in the drawer: the payments are in cash only. */
  totalAmount: number;
  cashiers: CashierDay[];
}

export interface SaleTotals {
  /** Before tax, after the discounts of the lines. */
  subtotal: number;
  /** Discount on the whole ticket, before tax. */
  discount: number;
  tax: number;
  /** VAT by rate, highest first. */
  taxes: VatLine[];
  stampDuty: number;
  total: number;
}

/** A rate in percent as hundredths of a percent: 12.5 % gives 1250. */
const hundredths = (rate: number | null | undefined) => Math.round((rate ?? 0) * 100);

/** The price after a discount, rounded to the millime like the API. */
export function discountedPrice(price: number, discountRate: number | null | undefined): number {
  return Math.round(toMillimes(price) * (10_000 - hundredths(discountRate)) / 10_000) / 1000;
}

/** A price with its VAT, rounded to the millime. Only to show it: the VAT is computed on the whole sale. */
export function withTax(amount: number, taxRate: number): number {
  return Math.round(toMillimes(amount) * (10_000 + hundredths(taxRate)) / 10_000) / 1000;
}

/**
 * The totals of a sale, rounded like the API (in whole millimes, never with decimals of TND).
 * @param lines the unit price is the catalogue price; the discount of each line is taken off here; a line
 *   without rate takes the one of the settings
 * @param discountRate percent off the whole ticket, before tax, shared between the VAT rates
 */
export function saleTotals(
  lines: { unitPrice: number; quantity: number; discountRate?: number | null; taxRate?: number }[],
  settings: Pick<SaleSettings, 'taxRate' | 'stampDuty'>,
  discountRate: number | null = null
): SaleTotals {
  const amounts = lines.map(line => ({
    rate: line.taxRate ?? settings.taxRate,
    millimes: toMillimes(discountedPrice(line.unitPrice, line.discountRate)) * line.quantity
  }));
  const subtotal = amounts.reduce((sum, line) => sum + line.millimes, 0);
  const discount = Math.round(subtotal * hundredths(discountRate) / 10_000);
  const taxes = vatBreakdown(amounts, discount);
  const tax = taxes.reduce((sum, line) => sum + toMillimes(line.taxAmount), 0);
  const stampDuty = toMillimes(settings.stampDuty);
  return {
    subtotal: subtotal / 1000, discount: discount / 1000, tax: tax / 1000, taxes, stampDuty: stampDuty / 1000,
    total: (subtotal - discount + tax + stampDuty) / 1000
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
