import { Product } from '../../core/models/product.models';
import { PurchaseOrder, Supplier } from '../../core/models/purchase.models';

/** Fixtures shared by the purchase specs. */
export const testSupplier: Supplier = {
  id: 4, name: 'Sotudis', contactName: null, email: null, phone: null, address: null, taxNumber: null, notes: null,
  active: true, createdAt: '2026-12-01T00:00:00Z', updatedAt: '2026-12-01T00:00:00Z'
};

export function testProduct(id: number, changes: Partial<Product> = {}): Product {
  return {
    id, reference: `REF-${id}`, name: `Produit ${id}`, description: null, purchasePrice: 6.5, sellingPrice: 10,
    quantity: 10, minimumStock: 1, lowStock: false, categoryId: 1, categoryName: 'Informatique', status: 'ACTIVE',
    version: 0, createdAt: '2026-01-01T00:00:00Z', updatedAt: '2026-01-01T00:00:00Z', ...changes
  };
}

export function testPurchaseOrder(changes: Partial<PurchaseOrder> = {}): PurchaseOrder {
  return {
    id: 9, orderNumber: 'BC-2026-00009', supplierId: 4, supplierName: 'Sotudis', orderDate: '2026-12-20',
    expectedDate: null, status: 'SENT', totalAmount: 105, notes: null, createdBy: 'manager@techdistrib.tn',
    createdAt: '2026-12-20T09:00:00Z', updatedAt: '2026-12-20T09:00:00Z', receptions: [],
    items: [
      { id: 1, productId: 1, productReference: 'REF-1', productName: 'Produit 1', quantity: 10, unitCost: 7.5,
        subtotal: 75, receivedQuantity: 4 },
      { id: 2, productId: 2, productReference: 'REF-2', productName: 'Produit 2', quantity: 5, unitCost: 6,
        subtotal: 30, receivedQuantity: 5 }
    ],
    ...changes
  };
}
