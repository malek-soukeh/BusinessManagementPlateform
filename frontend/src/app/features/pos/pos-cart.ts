import { Product } from '../../core/models/product.models';
import { SaleSettings, SaleTotals, discountedPrice, saleTotals, withTax } from '../../core/models/sale.models';

export interface CartLine {
  product: Product;
  quantity: number;
  /** Percent off the selling price; 0 for none. */
  discountRate: number;
}

/**
 * The ticket being rung up: its lines, their discounts and the discount of the whole ticket. Pure state, without
 * any call: the screen and its dialogs change it, the totals are computed like the API.
 */
export class PosCart {
  lines: CartLine[] = [];
  /** Percent off the whole ticket, before tax. */
  discountRate = 0;

  get isEmpty(): boolean {
    return this.lines.length === 0;
  }

  /** Units in the ticket. */
  get count(): number {
    return this.lines.reduce((sum, line) => sum + line.quantity, 0);
  }

  /** One more of this product, the newest line on top; the reason when the stock does not allow it. */
  add(product: Product): string | null {
    const line = this.lines.find(candidate => candidate.product.id === product.id);
    const wanted = (line?.quantity ?? 0) + 1;
    if (wanted > product.quantity) {
      return `${product.name} : stock épuisé (${product.quantity} disponible(s)).`;
    }
    if (line) {
      line.product = product;
      line.quantity = wanted;
    } else {
      this.lines = [{ product, quantity: 1, discountRate: 0 }, ...this.lines];
    }
    return null;
  }

  /** Kept between 1 and the stock. */
  setQuantity(line: CartLine, quantity: number): void {
    line.quantity = Math.max(1, Math.min(Math.trunc(quantity) || 1, line.product.quantity));
  }

  remove(line: CartLine): void {
    this.lines = this.lines.filter(candidate => candidate !== line);
  }

  clear(): void {
    this.lines = [];
    this.discountRate = 0;
  }

  totals(settings: Pick<SaleSettings, 'taxRate' | 'stampDuty'>): SaleTotals {
    return saleTotals(
      this.lines.map(line => ({
        unitPrice: line.product.sellingPrice, quantity: line.quantity, discountRate: line.discountRate, taxRate: line.product.taxRate
      })),
      settings, this.discountRate);
  }

  /** The unit price charged, with the VAT of the product, after the discount of the line. */
  unitPrice(line: CartLine, defaultRate: number): number {
    return withTax(discountedPrice(line.product.sellingPrice, line.discountRate), line.product.taxRate ?? defaultRate);
  }

  /** The line with tax, after its discount; shown only, the VAT is computed on the whole ticket. */
  lineTotal(line: CartLine, defaultRate: number): number {
    return withTax(discountedPrice(line.product.sellingPrice, line.discountRate) * line.quantity,
      line.product.taxRate ?? defaultRate);
  }

  /** The articles with tax before the discount of the ticket (the stamp duty is never discounted). */
  beforeTicketDiscount(settings: Pick<SaleSettings, 'taxRate' | 'stampDuty'>): number {
    const totals = saleTotals(this.lines.map(line => ({
      unitPrice: line.product.sellingPrice, quantity: line.quantity, discountRate: line.discountRate, taxRate: line.product.taxRate
    })), { taxRate: settings.taxRate, stampDuty: 0 });
    return totals.total;
  }

  /** The lines as the API wants them. */
  items(): { productId: number; quantity: number; discountRate: number | null }[] {
    return this.lines.map(line => ({
      productId: line.product.id, quantity: line.quantity, discountRate: line.discountRate || null
    }));
  }
}
