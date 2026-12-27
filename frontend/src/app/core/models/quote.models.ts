import { OrderItem } from './order.models';
import { VatLine } from './vat.models';

/**
 * Life of a quote (QuoteService): DRAFT → SENT → ACCEPTED or REJECTED; DRAFT and SENT become EXPIRED
 * after their validity date; SENT or ACCEPTED becomes CONVERTED once turned into an order.
 */
export type QuoteStatus = 'DRAFT' | 'SENT' | 'ACCEPTED' | 'REJECTED' | 'EXPIRED' | 'CONVERTED';

export const QUOTE_STATUSES: QuoteStatus[] = ['DRAFT', 'SENT', 'ACCEPTED', 'REJECTED', 'EXPIRED', 'CONVERTED'];

export const QUOTE_STATUS_LABELS: Record<QuoteStatus, string> = {
  DRAFT: 'Brouillon',
  SENT: 'Envoyé',
  ACCEPTED: 'Accepté',
  REJECTED: 'Refusé',
  EXPIRED: 'Expiré',
  CONVERTED: 'Transformé en commande'
};

/** Color family of each status (see .status-chip in styles.scss). */
export const QUOTE_STATUS_TONES: Record<QuoteStatus, string> = {
  DRAFT: 'muted',
  SENT: 'info',
  ACCEPTED: 'success',
  REJECTED: 'danger',
  EXPIRED: 'warning',
  CONVERTED: 'primary'
};

/** The status changes made by hand, as the API allows them (QuoteService.ALLOWED_TRANSITIONS). */
export const QUOTE_TRANSITIONS: Record<QuoteStatus, QuoteStatus[]> = {
  DRAFT: ['SENT'],
  SENT: ['ACCEPTED', 'REJECTED'],
  ACCEPTED: [],
  REJECTED: [],
  EXPIRED: [],
  CONVERTED: []
};

/** A quote can be turned into an order once sent (accepted or not), while it is still valid. */
export const CONVERTIBLE_QUOTE_STATUSES: QuoteStatus[] = ['SENT', 'ACCEPTED'];

/** Item of GET /api/quotes (dates are ISO yyyy-MM-dd). */
export interface QuoteSummary {
  id: number;
  quoteNumber: string;
  customerId: number;
  customerName: string;
  issueDate: string;
  validUntil: string;
  status: QuoteStatus;
  /** Total excluding tax. */
  totalAmount: number;
  /** Total including tax, without the stamp duty (added on the invoice). */
  totalWithTax: number;
  /** The order the quote was turned into, if any. */
  orderId: number | null;
  orderNumber: string | null;
  createdBy: string;
}

/** Response of GET /api/quotes/{id}, POST, PUT, PATCH status and convert. */
export interface Quote extends QuoteSummary {
  /** VAT rate in percent when all the lines have the same one; null otherwise (see the taxes). */
  taxRate: number | null;
  /** VAT by rate, highest first. */
  taxes?: VatLine[];
  taxAmount: number;
  notes: string | null;
  items: OrderItem[];
  createdAt: string;
  updatedAt: string;
}

/** Body of POST /api/quotes and PUT /api/quotes/{id}. Without validity date, the API gives 30 days. */
export interface QuotePayload {
  customerId: number;
  validUntil: string | null;
  notes: string | null;
  items: { productId: number; quantity: number }[];
}

export interface QuoteQuery {
  /** Searched in the quote number and the customer (company, last name). */
  q: string;
  status: QuoteStatus | '';
  customerId: number | null;
  page: number;
  size: number;
}

/** Same bound as the API for the notes of a quote. */
export const MAX_QUOTE_NOTES = 1000;

/** Whether the validity date (yyyy-MM-dd) is past: a quote is still valid on its last day. */
export function isQuoteOutdated(validUntil: string, todayIsoDate: string): boolean {
  return validUntil < todayIsoDate;
}
