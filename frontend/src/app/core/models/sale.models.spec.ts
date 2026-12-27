import { discountedPrice, newRequestId, saleTotals, withTax } from './sale.models';

describe('sale models', () => {
  it('computes the totals like the API', () => {
    expect(saleTotals([{ unitPrice: 10, quantity: 3 }, { unitPrice: 0.1, quantity: 3 }], { taxRate: 19, stampDuty: 1 }))
      .toEqual(jasmine.objectContaining({ subtotal: 30.3, discount: 0, tax: 5.757, stampDuty: 1, total: 37.057 }));
  });

  it('takes off the discount of each line, then the one of the ticket, before the tax', () => {
    expect(saleTotals([{ unitPrice: 10, quantity: 2, discountRate: 10 }], { taxRate: 19, stampDuty: 1 }, 5))
      .toEqual(jasmine.objectContaining({ subtotal: 18, discount: 0.9, tax: 3.249, stampDuty: 1, total: 21.349 }));
  });

  it('computes the VAT of each rate, the discount of the ticket shared between them', () => {
    // 20.000 at 19 % and 10.000 at 7 %, 10 % off: 2.000 on the first, 1.000 on the second.
    const totals = saleTotals([{ unitPrice: 20, quantity: 1, taxRate: 19 }, { unitPrice: 10, quantity: 1, taxRate: 7 }],
      { taxRate: 19, stampDuty: 1 }, 10);
    expect(totals.taxes).toEqual([{ rate: 19, taxable: 18, taxAmount: 3.42 }, { rate: 7, taxable: 9, taxAmount: 0.63 }]);
    expect(totals.total).toBe(32.05);
    expect(discountedPrice(2.5, 12.5)).toBe(2.188);
  });

  it('rounds half a millime up, like the API', () => {
    // 0.050 x 19 % = 0.0095: 0.010.
    expect(saleTotals([{ unitPrice: 0.05, quantity: 1 }], { taxRate: 19, stampDuty: 0 }).tax).toBe(0.01);
    expect(saleTotals([{ unitPrice: 1, quantity: 1 }], { taxRate: 7.5, stampDuty: 0 }).total).toBe(1.075);
  });

  it('shows a price with its tax', () => {
    expect(withTax(10, 19)).toBe(11.9);
  });

  it('makes a different valid identifier for each sale', () => {
    const id = newRequestId();

    expect(id).toMatch(/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/);
    expect(newRequestId()).not.toBe(id);
  });
});
