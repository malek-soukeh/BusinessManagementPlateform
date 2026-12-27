import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { environment } from '../../../environments/environment';
import { PurchaseOrderService } from './purchase-order.service';
import { SupplierService } from './supplier.service';

describe('PurchaseOrderService and SupplierService', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('calls the purchase order routes', () => {
    const service = TestBed.inject(PurchaseOrderService);
    const url = `${environment.apiUrl}/purchase-orders`;

    service.list({ q: ' bc ', status: 'SENT', page: 1, size: 20 }).subscribe();
    service.changeStatus(4, 'SENT').subscribe();
    service.receive(4, { items: [{ itemId: 9, quantity: 3 }], note: null }).subscribe();

    const list = http.expectOne(req => req.url === url);
    expect(list.request.params.get('q')).toBe('bc');
    expect(list.request.params.get('status')).toBe('SENT');
    list.flush({ content: [], page: 1, size: 20, totalElements: 0, totalPages: 0 });
    const status = http.expectOne(`${url}/4/status`);
    expect(status.request.method).toBe('PATCH');
    expect(status.request.body).toEqual({ status: 'SENT' });
    status.flush({});
    const reception = http.expectOne(`${url}/4/receptions`);
    expect(reception.request.body).toEqual({ items: [{ itemId: 9, quantity: 3 }], note: null });
    reception.flush({});
  });

  it('lists the active suppliers only when asked', () => {
    const service = TestBed.inject(SupplierService);

    service.list({ q: '', active: true, page: 0, size: 10 }).subscribe();
    service.activate(3).subscribe();

    const list = http.expectOne(req => req.url === `${environment.apiUrl}/suppliers`);
    expect(list.request.params.get('active')).toBe('true');
    expect(list.request.params.has('q')).toBeFalse();
    list.flush({ content: [], page: 0, size: 10, totalElements: 0, totalPages: 0 });
    http.expectOne(`${environment.apiUrl}/suppliers/3/activate`).flush({});
  });
});
