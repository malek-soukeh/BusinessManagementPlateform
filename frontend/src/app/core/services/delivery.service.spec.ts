import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { environment } from '../../../environments/environment';
import { translateApiError } from '../utils/api-messages';
import { DeliveryService } from './delivery.service';

describe('DeliveryService', () => {
  let service: DeliveryService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    service = TestBed.inject(DeliveryService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lists the deliveries to make or done', () => {
    service.list(true, 1, 20).subscribe();

    http.expectOne(`${environment.apiUrl}/deliveries?delivered=true&page=1&size=20`).flush({});
  });

  it('moves a delivery', () => {
    service.start(9).subscribe();
    expect(http.expectOne(`${environment.apiUrl}/deliveries/9/start`).request.method).toBe('POST');

    service.fail(9, 'REFUSED', null).subscribe();
    expect(http.expectOne(`${environment.apiUrl}/deliveries/9/fail`).request.body).toEqual({ reason: 'REFUSED', note: null });

    service.complete(9, 'Sami', 'CARD').subscribe();
    expect(http.expectOne(`${environment.apiUrl}/deliveries/9/complete`).request.body).toEqual({ recipientName: 'Sami', paymentMethod: 'CARD' });
    service.refuse(9, { reason: 'Abîmé', items: [{ orderItemId: 1, quantity: 1 }] }).subscribe();
    expect(http.expectOne(`${environment.apiUrl}/deliveries/9/refusal`).request.body.reason).toBe('Abîmé');
    service.invoice(9).subscribe();
    http.expectOne(`${environment.apiUrl}/deliveries/9/invoice`);
    service.createCreditNote(9, { reason: 'Abîmé', restock: true, refundMethod: null, items: [] }).subscribe();
    expect(http.expectOne(`${environment.apiUrl}/deliveries/9/credit-notes`).request.method).toBe('POST');

    service.failByManager(7, 'OTHER', 'Panne').subscribe();
    expect(http.expectOne(`${environment.apiUrl}/orders/7/delivery-failure`).request.body).toEqual({ reason: 'OTHER', note: 'Panne' });
  });

  it('reads an order without delivery as null, and gives it to a courier', () => {
    let result: unknown = 'unset';
    service.findByOrder(7).subscribe(delivery => (result = delivery));
    http.expectOne(`${environment.apiUrl}/orders/7/delivery`).flush(null, { status: 204, statusText: 'No Content' });
    expect(result).toBeNull();

    const payload = { courierId: 6, address: 'Tunis', phone: null, plannedDate: null, note: null };
    service.assign(7, payload).subscribe();
    const request = http.expectOne(`${environment.apiUrl}/orders/7/delivery`).request;
    expect(request.method).toBe('PUT');
    expect(request.body).toEqual(payload);
  });

  it('has its refusals in French', () => {
    expect(translateApiError('ORDER_NOT_DELIVERABLE',
      'Only CONFIRMED or SHIPPED orders can be given to a courier, current status: PENDING')).toContain('confirmée ou expédiée');
    expect(translateApiError('INVALID_COURIER', 'Not an active courier: 6')).toContain('livreur actif');
  });
});
