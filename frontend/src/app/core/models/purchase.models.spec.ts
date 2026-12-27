import { formatWantedProducts, parseWantedProducts } from './purchase.models';

describe('purchase models', () => {
  it('reads the products asked for by the restock page, and ignores what is wrong', () => {
    expect(parseWantedProducts('12:30,7:5,x:1,3:0,4')).toEqual([{ productId: 12, quantity: 30 }, { productId: 7, quantity: 5 }]);
    expect(parseWantedProducts(null)).toEqual([]);
    expect(formatWantedProducts([{ productId: 12, quantity: 30 }, { productId: 7, quantity: 5 }])).toBe('12:30,7:5');
  });
});
