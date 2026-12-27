import { vatBreakdown, vatLines } from './vat.models';

describe('vat models', () => {
  it('adds the lines up by rate, highest first', () => {
    expect(vatBreakdown([{ rate: 7, millimes: 10_000 }, { rate: 19, millimes: 100_000 }, { rate: 19, millimes: 50_000 }]))
      .toEqual([{ rate: 19, taxable: 150, taxAmount: 28.5 }, { rate: 7, taxable: 10, taxAmount: 0.7 }]);
  });

  it('shares the discount like the API, the last rate taking the rounding', () => {
    expect(vatBreakdown([{ rate: 19, millimes: 200_000 }, { rate: 7, millimes: 100_000 }], 10_000)).toEqual([
      { rate: 19, taxable: 193.333, taxAmount: 36.733 }, { rate: 7, taxable: 96.667, taxAmount: 6.767 }
    ]);
  });

  it('falls back on the single rate of a document without detail', () => {
    expect(vatLines({ taxRate: 19, taxAmount: 3.8 })).toEqual([{ rate: 19, taxable: 0, taxAmount: 3.8 }]);
  });
});
