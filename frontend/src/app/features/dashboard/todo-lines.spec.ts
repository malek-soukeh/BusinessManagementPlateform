import { todoLines } from './todo-lines';

describe('todoLines', () => {
  const all = () => true;

  it('writes each line in French, singular or plural, with the page to open', () => {
    const lines = todoLines([
      { code: 'FAILED_DELIVERIES', count: 1 },
      { code: 'ORDERS_TO_CONFIRM', count: 3 },
      { code: 'EXPIRING_QUOTES', count: 2 }
    ], all);

    expect(lines.map(line => line.text)).toEqual([
      '1 livraison échouée à replanifier avant son annulation',
      '3 commandes à confirmer',
      '2 devis envoyés expirent dans les 3 jours'
    ]);
    expect(lines[0].tone).toBe('danger');
    expect(lines[1].link).toBe('/orders');
    expect(lines[1].queryParams).toEqual({ status: 'PENDING' });
  });

  it('sends the management to the restock page and an employee to the products under the minimum', () => {
    const items = [{ code: 'LOW_STOCK' as const, count: 4 }];

    expect(todoLines(items, all)[0].link).toBe('/restock');
    const employee = todoLines(items, route => route !== '/restock')[0];
    expect(employee.link).toBe('/products');
    expect(employee.queryParams).toEqual({ lowStock: 'true' });
  });

  it('gives no link to a page the role may not open, and leaves out an unknown code', () => {
    const lines = todoLines([
      { code: 'CASH_TO_COLLECT', count: 2 },
      { code: 'SOMETHING_NEW' as never, count: 1 }
    ], route => route !== '/deliveries');

    expect(lines.length).toBe(1);
    expect(lines[0].text).toBe('2 livreurs ont des encaissements à remettre');
    expect(lines[0].link).toBeNull();
  });
});
