import { PaymentMethod } from './payment.models';

/** A payment collected by the courier, or a refund he gave (negative amount). */
export interface CashItem {
  kind: 'PAYMENT' | 'REFUND';
  id: number;
  date: string | null;
  orderNumber: string;
  invoiceNumber: string;
  customerName: string;
  method: PaymentMethod;
  amount: number;
}

/** What a courier holds since his last handover. Card and transfer go straight to the bank. */
export interface CourierCash {
  courierId: number;
  courierName: string;
  /** Cash collected less cash given back; negative when the courier advanced money. */
  cashAmount: number;
  checkCount: number;
  checkAmount: number;
  items: CashItem[];
}

export interface CashHandover {
  id: number;
  courierId: number;
  courierName: string;
  receivedBy: string;
  handedAt: string;
  expectedCash: number;
  receivedCash: number;
  difference: number;
  checkCount: number;
  checkAmount: number;
  note: string | null;
}

/** Body of POST /api/couriers/{id}/handovers. */
export interface HandoverPayload {
  /** As shown: refused when it changed meanwhile. */
  expectedCash: number;
  receivedCash: number;
  /** Needed when the cash counted differs. */
  note: string | null;
}
