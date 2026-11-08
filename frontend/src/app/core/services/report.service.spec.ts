import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { environment } from '../../../environments/environment';
import { ReportService } from './report.service';

describe('ReportService', () => {
  const period = { from: '2026-10-01', to: '2026-10-31' };
  const base = `${environment.apiUrl}/reports`;
  let service: ReportService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    service = TestBed.inject(ReportService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('asks the sales with the granularity and the period', () => {
    service.sales('MONTH', period).subscribe();

    const request = http.expectOne(req => req.url === `${base}/sales`);
    expect(request.request.method).toBe('GET');
    expect(request.request.params.get('granularity')).toBe('MONTH');
    expect(request.request.params.get('from')).toBe('2026-10-01');
    expect(request.request.params.get('to')).toBe('2026-10-31');
    request.flush({});
  });

  it('asks the sales per product and per customer for the period', () => {
    service.salesByProduct(period).subscribe();
    service.salesByCustomer(period).subscribe();

    const products = http.expectOne(req => req.url === `${base}/sales/products`);
    const customers = http.expectOne(req => req.url === `${base}/sales/customers`);
    expect(products.request.params.get('from')).toBe('2026-10-01');
    expect(customers.request.params.get('to')).toBe('2026-10-31');
    products.flush([]);
    customers.flush([]);
  });

  it('asks the best and the least sold products, 5 by default', () => {
    service.bestSellers(period).subscribe();
    service.leastSold(period, 8).subscribe();

    const best = http.expectOne(req => req.url === `${base}/products/best-sellers`);
    const least = http.expectOne(req => req.url === `${base}/products/least-sold`);
    expect(best.request.params.get('limit')).toBe('5');
    expect(least.request.params.get('limit')).toBe('8');
    expect(least.request.params.get('from')).toBe('2026-10-01');
    best.flush([]);
    least.flush([]);
  });

  it('asks the stock alerts and the orders per status without any parameter', () => {
    service.stockAlerts().subscribe();
    service.ordersByStatus().subscribe();

    const stock = http.expectOne(`${base}/products/stock-alerts`);
    const orders = http.expectOne(`${base}/orders/by-status`);
    expect(stock.request.method).toBe('GET');
    expect(orders.request.method).toBe('GET');
    stock.flush({ outOfStock: [], lowStock: [] });
    orders.flush({ counts: {}, total: 0 });
  });
});
