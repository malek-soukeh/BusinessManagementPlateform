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
  productReference: string;
  productName: string;
  quantity: number;
}

/** A delivery. The API never sends any price with it. */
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
