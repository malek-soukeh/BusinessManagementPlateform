import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { environment } from '../../../environments/environment';
import { SalePayload } from '../models/sale.models';
import { translateApiError } from '../utils/api-messages';
import { SaleService } from './sale.service';

describe('SaleService', () => {
  const url = `${environment.apiUrl}/sales`;
  let service: SaleService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    service = TestBed.inject(SaleService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('sells, lists and reads the settings', () => {
    const payload: SalePayload = {
      requestId: 'id', customerId: null, items: [{ productId: 4, quantity: 2, discountRate: null }], discountRate: null,
      tenders: [{ method: 'CASH', amount: 12, cashReceived: 20 }], expectedTotal: 12
    };
    service.sell(payload).subscribe();
    const request = http.expectOne(url).request;
    expect(request.method).toBe('POST');
    expect(request.body).toEqual(payload);

    service.list(1, 20).subscribe();
    http.expectOne(`${url}?page=1&size=20`);
    service.settings().subscribe();
    http.expectOne(`${url}/settings`);
    service.customers('sa mi').subscribe();
    http.expectOne(`${url}/customers?q=sa%20mi`);
  });

  it('cancels a sale, with the agreement of a manager for a cashier', () => {
    service.cancel(7, { reason: 'Erreur', approverId: 2, approverPin: '4821' }).subscribe();
    expect(http.expectOne(`${url}/7/cancel`).request.body).toEqual({ reason: 'Erreur', approverId: 2, approverPin: '4821' });

    service.approvers().subscribe();
    http.expectOne(`${url}/approvers`);
  });

  it('reads the sales of a day', () => {
    service.day().subscribe();
    expect(http.expectOne(`${url}/day`).request.params.has('date')).toBeFalse();
    service.day('2026-12-20').subscribe();
    http.expectOne(`${url}/day?date=2026-12-20`);
  });

  it('has its refusals in French', () => {
    expect(translateApiError('SALE_TOTAL_CHANGED', 'The total of the sale is 12.000, not 11.000')).toContain('prix a changé');
    expect(translateApiError('CASH_RECEIVED_TOO_LOW', 'The cash received is less than the total: 12.000')).toContain('inférieur');
  });
});
