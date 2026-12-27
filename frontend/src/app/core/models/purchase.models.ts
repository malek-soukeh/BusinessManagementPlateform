/** A company the products are bought from (GET /api/suppliers). */
export interface Supplier {
  id: number;
  name: string;
  contactName: string | null;
  email: string | null;
  phone: string | null;
  address: string | null;
  /** Matricule fiscal, unique when given. */
  taxNumber: string | null;
  notes: string | null;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

/** Body of POST and PUT /api/suppliers. */
export interface SupplierPayload {
  name: string;
  contactName: string | null;
  email: string | null;
  phone: string | null;
  address: string | null;
  taxNumber: string | null;
  notes: string | null;
}

export interface SupplierQuery {
  q: string;
  /** null: active and inactive. */
  active: boolean | null;
  page: number;
  size: number;
}

export type PurchaseOrderStatus = 'DRAFT' | 'SENT' | 'PARTIALLY_RECEIVED' | 'RECEIVED' | 'CLOSED' | 'CANCELLED';

export const PURCHASE_STATUSES: PurchaseOrderStatus[] = ['DRAFT', 'SENT', 'PARTIALLY_RECEIVED', 'RECEIVED', 'CLOSED', 'CANCELLED'];

export const PURCHASE_STATUS_LABELS: Record<PurchaseOrderStatus, string> = {
  DRAFT: 'Brouillon',
  SENT: 'Envoyé',
  PARTIALLY_RECEIVED: 'Reçu en partie',
  RECEIVED: 'Reçu',
  CLOSED: 'Soldé',
  CANCELLED: 'Annulé'
};

export const PURCHASE_STATUS_TONES: Record<PurchaseOrderStatus, string> = {
  DRAFT: 'tone-muted',
  SENT: 'tone-info',
  PARTIALLY_RECEIVED: 'tone-warning',
  RECEIVED: 'tone-success',
  CLOSED: 'tone-success',
  CANCELLED: 'tone-danger'
};

/** Response of GET /api/purchase-orders (one page). */
export interface PurchaseOrderSummary {
  id: number;
  orderNumber: string;
  supplierId: number;
  supplierName: string;
  orderDate: string;
  expectedDate: string | null;
  status: PurchaseOrderStatus;
  /** Excluding tax. */
  totalAmount: number;
  itemCount: number;
}

export interface PurchaseOrderItem {
  id: number;
  productId: number;
  productReference: string;
  productName: string;
  quantity: number;
  /** Cost excluding tax agreed with the supplier. */
  unitCost: number;
  subtotal: number;
  receivedQuantity: number;
}

export interface PurchaseReception {
  receivedAt: string;
  productReference: string;
  productName: string;
  quantity: number;
  receivedBy: string;
  note: string | null;
}

export interface PurchaseOrder extends Omit<PurchaseOrderSummary, 'itemCount'> {
  notes: string | null;
  createdBy: string;
  items: PurchaseOrderItem[];
  receptions: PurchaseReception[];
  createdAt: string;
  updatedAt: string;
}

/** Body of POST and PUT /api/purchase-orders. */
export interface PurchaseOrderPayload {
  supplierId: number;
  expectedDate: string | null;
  notes: string | null;
  items: { productId: number; quantity: number; unitCost: number }[];
}

export interface PurchaseOrderQuery {
  q: string;
  status: PurchaseOrderStatus | '';
  page: number;
  size: number;
}

/** Body of POST /api/purchase-orders/{id}/receptions. */
export interface ReceptionPayload {
  items: { itemId: number; quantity: number }[];
  note: string | null;
}

/** The lines asked for by the restock page: "12:30,7:5" means 30 units of product 12 and 5 of product 7. */
export function parseWantedProducts(value: string | null): { productId: number; quantity: number }[] {
  return (value ?? '').split(',')
    .map(part => part.split(':').map(Number))
    .filter(([id, quantity]) => Number.isInteger(id) && id > 0 && Number.isInteger(quantity) && quantity > 0)
    .map(([productId, quantity]) => ({ productId, quantity }));
}

export function formatWantedProducts(lines: { productId: number; quantity: number }[]): string {
  return lines.map(line => `${line.productId}:${line.quantity}`).join(',');
}
