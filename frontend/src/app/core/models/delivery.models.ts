/** Progress of a delivery: the status of its order, once confirmed. */
export type DeliveryStatus = 'CONFIRMED' | 'SHIPPED' | 'DELIVERED' | 'CANCELLED';

export const DELIVERY_STATUS_LABELS: Record<DeliveryStatus, string> = {
  CONFIRMED: 'À livrer',
  SHIPPED: 'En route',
  DELIVERED: 'Livrée',
  CANCELLED: 'Annulée'
};

export const DELIVERY_STATUS_TONES: Record<DeliveryStatus, string> = {
  CONFIRMED: 'info',
  SHIPPED: 'primary',
  DELIVERED: 'success',
  CANCELLED: 'muted'
};

export type DeliveryFailureReason = 'CUSTOMER_ABSENT' | 'REFUSED' | 'WRONG_ADDRESS' | 'OTHER';

export const DELIVERY_FAILURE_LABELS: Record<DeliveryFailureReason, string> = {
  CUSTOMER_ABSENT: 'Client absent',
  REFUSED: 'Marchandise refusée',
  WRONG_ADDRESS: 'Adresse introuvable',
  OTHER: 'Autre raison'
};

export interface DeliveryItem {
  /** The line of the order, for a partial refusal. */
  orderItemId?: number;
  productReference: string;
  productName: string;
  quantity: number;
}

/** Body of POST /api/deliveries/{id}/refusal: the units the customer does not take. */
export interface RefusalPayload {
  reason: string;
  items: { orderItemId: number; quantity: number }[];
}

/** A delivery. Its only amount is the one the courier collects. */
export interface Delivery {
  id: number;
  orderId: number;
  orderNumber: string;
  status: DeliveryStatus;
  customerName: string;
  customerCompany: string | null;
  address: string;
  phone: string | null;
  /** yyyy-MM-dd. */
  plannedDate: string | null;
  /** Instructions for the courier. */
  note: string | null;
  courierId: number;
  courierName: string;
  startedAt: string | null;
  deliveredAt: string | null;
  /** Who received the goods. */
  recipientName: string | null;
  failedAttempts: number;
  /** Last failure, cleared once the delivery is planned or started again. */
  failedAt: string | null;
  failureReason: DeliveryFailureReason | null;
  failureNote: string | null;
  /** The order is cancelled by itself at this moment unless the delivery is planned again. */
  autoCancelAt?: string | null;
  /** What the customer pays at the delivery, tax included; null when no invoice will be made by itself. */
  amountDue?: number | null;
  items: DeliveryItem[];
}

/** An active courier (GET /api/deliveries/couriers). */
export interface Courier {
  id: number;
  name: string;
  phone: string | null;
}

/** Body of PUT /api/orders/{id}/delivery. */
export interface DeliveryPayload {
  courierId: number;
  address: string;
  phone: string | null;
  plannedDate: string | null;
  note: string | null;
}
