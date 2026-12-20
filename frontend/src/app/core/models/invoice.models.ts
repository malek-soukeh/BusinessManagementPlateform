import { OrderItem, OrderStatus } from './order.models';
import { PaymentMethod, toMillimes } from './payment.models';

/** DRAFT exists in the database but the API never creates a draft: an invoice is ISSUED at once. */
export type InvoiceStatus = 'DRAFT' | 'ISSUED' | 'PAID' | 'OVERDUE' | 'CANCELLED';
export type PaymentStatus = 'UNPAID' | 'PARTIALLY_PAID' | 'PAID';

/** The statuses that can be filtered on (a draft never appears). */
export const INVOICE_STATUSES: InvoiceStatus[] = ['ISSUED', 'OVERDUE', 'PAID', 'CANCELLED'];
export const PAYMENT_STATUSES: PaymentStatus[] = ['UNPAID', 'PARTIALLY_PAID', 'PAID'];

export const INVOICE_STATUS_LABELS: Record<InvoiceStatus, string> = {
  DRAFT: 'Brouillon',
  ISSUED: 'Émise',
  PAID: 'Payée',
  OVERDUE: 'En retard',
  CANCELLED: 'Annulée'
};

export const INVOICE_STATUS_TONES: Record<InvoiceStatus, string> = {
  DRAFT: 'muted',
  ISSUED: 'info',
  PAID: 'success',
  OVERDUE: 'danger',
  CANCELLED: 'muted'
};

export const PAYMENT_STATUS_LABELS: Record<PaymentStatus, string> = {
  UNPAID: 'Non payée',
  PARTIALLY_PAID: 'Partiellement payée',
  PAID: 'Payée'
};

export const PAYMENT_STATUS_TONES: Record<PaymentStatus, string> = {
  UNPAID: 'warning',
  PARTIALLY_PAID: 'info',
  PAID: 'success'
};

/** The order statuses that can be invoiced (InvoiceService.INVOICEABLE_STATUSES). */
export const INVOICEABLE_ORDER_STATUSES: OrderStatus[] = ['CONFIRMED', 'SHIPPED', 'DELIVERED'];

/**
 * Tax rate and stamp duty applied by the API to a new invoice (app.invoice.tax-rate, 19 % by default;
 * app.invoice.stamp-duty, 1 TND by default). The UI only uses them for the preview before creation:
 * the invoice then carries its own rate and stamp duty.
 */
export const DEFAULT_TAX_RATE = 19;
export const DEFAULT_STAMP_DUTY = 1;

/** Item of GET /api/invoices (dates are ISO yyyy-MM-dd). */
export interface InvoiceSummary {
  id: number;
  invoiceNumber: string;
  orderId: number;
  orderNumber: string;
  customerId: number;
  customerName: string;
  issueDate: string;
  dueDate: string;
  /** Total including tax. */
  totalAmount: number;
  /** Sum of the payments received, computed by the API. */
  paidAmount: number;
  /** What is left to pay: never negative, 0 on a cancelled invoice (computed by the API). */
  remainingAmount: number;
  status: InvoiceStatus;
  paymentStatus: PaymentStatus;
}

/** Response of GET /api/invoices/{id}, POST and cancel. */
export interface Invoice extends InvoiceSummary {
  orderStatus?: OrderStatus;
  /** Order total, excluding tax. */
  subtotal: number;
  taxAmount: number;
  discount: number;
  /** VAT rate in percent the invoice was issued with. */
  taxRate: number;
  /** Stamp duty (timbre fiscal) included in the total; 0 on the invoices issued before it existed. */
  stampDuty: number;
  /** Sum of the credit notes: the customer owes the total less this. */
  creditedAmount?: number;
  /** Part of the credit notes given back to him. */
  refundedAmount?: number;
  items: OrderItem[];
  createdAt: string;
  updatedAt: string;
}

/** Item of GET /api/invoices/{id}/credit-notes (the newest first) and response of POST. */
export interface CreditNote {
  id: number;
  creditNoteNumber: string;
  invoiceId: number;
  issueDate: string;
  reason: string;
  /** The goods went back to the stock. */
  restocked: boolean;
  totalAmount: number;
  refundAmount: number;
  refundMethod: PaymentMethod | null;
  createdBy: string;
  items: { productReference: string; productName: string; quantity: number; subtotal: number }[];
}

/** Body of POST /api/invoices/{id}/credit-notes. */
export interface CreditNotePayload {
  reason: string;
  restock: boolean;
  /** Needed only when money has to be given back. */
  refundMethod: PaymentMethod | null;
  items: { orderItemId: number; quantity: number }[];
}

/**
 * What a return will credit and give back, in TND, for the quantity returned of each line (by line id).
 * Same rule as the API (CreditNoteService): share of the discount and of the VAT rounded down; the return of
 * the last units credits all that is left of the invoice, stamp duty included.
 */
export function returnAmounts(invoice: Invoice, quantities: Record<number, number>): { credit: number; refund: number } {
  const millimes = (amount: number | undefined) => BigInt(toMillimes(amount ?? 0));
  const left = (item: OrderItem) => item.quantity - (item.returnedQuantity ?? 0);
  const net = millimes(invoice.totalAmount) - millimes(invoice.creditedAmount);
  let credit = net;
  if (!invoice.items.every(item => (quantities[item.id] ?? 0) === left(item))) {
    const subtotal = millimes(invoice.subtotal);
    const returned = invoice.items.reduce(
      (sum, item) => sum + millimes(item.unitPrice) * BigInt(quantities[item.id] ?? 0), 0n);
    const share = (amount: number) => (subtotal === 0n ? 0n : (millimes(amount) * returned) / subtotal);
    credit = returned - share(invoice.discount) + share(invoice.taxAmount);
  }
  const refund = millimes(invoice.paidAmount) - millimes(invoice.refundedAmount) - (net - credit);
  return { credit: Number(credit) / 1000, refund: refund > 0n ? Number(refund) / 1000 : 0 };
}

/** Body of POST /api/invoices: without discount nor due date, the API uses 0 and 30 days. */
export interface InvoiceCreatePayload {
  orderId: number;
  discount: number | null;
  /** ISO yyyy-MM-dd, not before today. */
  dueDate: string | null;
}

export interface InvoiceQuery {
  /** Searched in the invoice number and the order number. */
  q: string;
  status: InvoiceStatus | '';
  paymentStatus: PaymentStatus | '';
  page: number;
  size: number;
}

/** The API cancels an issued or overdue invoice, and only without payment nor credit note. */
export function canCancelInvoice(invoice: Pick<Invoice, 'status' | 'paymentStatus' | 'creditedAmount'>): boolean {
  return (invoice.status === 'ISSUED' || invoice.status === 'OVERDUE') && invoice.paymentStatus === 'UNPAID'
    && !invoice.creditedAmount;
}

/** Whole days since the due date (yyyy-MM-dd), 0 when it is not past. */
export function daysOverdue(dueDate: string, today = new Date()): number {
  const [year, month, day] = dueDate.split('-').map(Number);
  const due = new Date(year, month - 1, day).getTime();
  const start = new Date(today.getFullYear(), today.getMonth(), today.getDate()).getTime();
  return Math.max(Math.round((start - due) / 86_400_000), 0);
}

/** Today as yyyy-MM-dd in the local time zone (the API compares with its own local date). */
export function todayIso(today = new Date()): string {
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${today.getFullYear()}-${pad(today.getMonth() + 1)}-${pad(today.getDate())}`;
}
