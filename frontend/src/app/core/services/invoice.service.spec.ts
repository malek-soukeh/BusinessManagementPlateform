import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { environment } from '../../../environments/environment';
import { Invoice, InvoiceSummary, canCancelInvoice, returnAmounts, todayIso } from '../models/invoice.models';
import { InvoiceService } from './invoice.service';

describe('InvoiceService', () => {
  const url = `${environment.apiUrl}/invoices`;
  const summary = (id: number, orderId: number): InvoiceSummary => ({
    id, invoiceNumber: `INV-2026-0000${id}`, orderId, orderNumber: `ORD-2026-0000${orderId}`, customerId: 3,
    customerName: 'Sami Trabelsi', issueDate: '2026-10-01', dueDate: '2026-10-31', totalAmount: 119,
    paidAmount: 0, remainingAmount: 0, status: 'ISSUED', paymentStatus: 'UNPAID'
  });

  let service: InvoiceService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    service = TestBed.inject(InvoiceService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lists the invoices, newest first, with the filters', () => {
    service.list({ q: ' INV ', status: 'ISSUED', paymentStatus: 'UNPAID', page: 2, size: 20 }).subscribe();

    const params = http.expectOne(req => req.url === url).request.params;
    expect(params.get('sort')).toBe('id,desc');
    expect(params.get('q')).toBe('INV');
    expect(params.get('status')).toBe('ISSUED');
    expect(params.get('paymentStatus')).toBe('UNPAID');
    expect(params.get('page')).toBe('2');
  });

  it('leaves out the empty filters', () => {
    service.list({ q: '', status: '', paymentStatus: '', page: 0, size: 10 }).subscribe();

    expect(http.expectOne(req => req.url === url).request.params.keys().sort()).toEqual(['page', 'size', 'sort']);
  });

  it('finds the invoice of the exact order among the search results', () => {
    let found: InvoiceSummary | null | undefined;
    service.findByOrder(1, 'ORD-2026-00001').subscribe(result => (found = result));

    const request = http.expectOne(req => req.url === url);
    expect(request.request.params.get('q')).toBe('ORD-2026-00001');
    // ORD-2026-00001 also matches ORD-2026-00010.
    request.flush({ content: [summary(5, 10), summary(4, 1)], page: 0, size: 20, totalElements: 2, totalPages: 1 });

    expect(found?.id).toBe(4);
  });

  it('ignores the cancelled invoices of the order and finds the active one', () => {
    let found: InvoiceSummary | null | undefined;
    service.findByOrder(1, 'ORD-2026-00001').subscribe(result => (found = result));

    // Newest first: the active invoice was created after the cancelled one.
    http.expectOne(req => req.url === url).flush({
      content: [summary(7, 1), { ...summary(4, 1), status: 'CANCELLED' }],
      page: 0, size: 20, totalElements: 2, totalPages: 1
    });

    expect(found?.id).toBe(7);
  });

  it('answers null when the only invoice of the order is cancelled', () => {
    let found: InvoiceSummary | null | undefined;
    service.findByOrder(1, 'ORD-2026-00001').subscribe(result => (found = result));

    http.expectOne(req => req.url === url).flush({
      content: [{ ...summary(4, 1), status: 'CANCELLED' }],
      page: 0, size: 20, totalElements: 1, totalPages: 1
    });

    expect(found).toBeNull();
  });

  it('answers null when the order has no invoice', () => {
    let found: InvoiceSummary | null | undefined;
    service.findByOrder(1, 'ORD-2026-00001').subscribe(result => (found = result));

    http.expectOne(req => req.url === url).flush({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });

    expect(found).toBeNull();
  });

  it('downloads the PDF of an invoice as a file', () => {
    let received: Blob | null = null;
    service.downloadPdf(4).subscribe(pdf => (received = pdf));

    const request = http.expectOne(`${url}/4/pdf`);
    expect(request.request.method).toBe('GET');
    expect(request.request.responseType).toBe('blob');
    const pdf = new Blob(['%PDF-'], { type: 'application/pdf' });
    request.flush(pdf);

    expect(received as Blob | null).toBe(pdf);
  });

  it('reads, creates and cancels an invoice', () => {
    service.get(4).subscribe();
    service.create({ orderId: 1, discount: 10, paymentMethod: 'CARD' }).subscribe();
    service.cancel(4).subscribe();

    const requests = http.match(req => req.url.startsWith(url));
    expect(requests.map(req => `${req.request.method} ${req.request.url}`)).toEqual([
      `GET ${url}/4`, `POST ${url}`, `POST ${url}/4/cancel`
    ]);
    expect(requests[1].request.body).toEqual({ orderId: 1, discount: 10, paymentMethod: 'CARD' });
  });
});

describe('invoice rules', () => {
  /** 3 units at 10, 1 of discount: 29 + 5.51 of VAT + 1 of stamp duty. */
  const invoice = {
    subtotal: 30, discount: 1, taxAmount: 5.51, stampDuty: 1, totalAmount: 35.51, paidAmount: 0,
    creditedAmount: 0, refundedAmount: 0, items: [{ id: 1, unitPrice: 10, quantity: 3, returnedQuantity: 0 }]
  } as Invoice;

  it('computes what a return credits and gives back, like the API', () => {
    expect(returnAmounts(invoice, {})).toEqual({ credit: 0, refund: 0 });
    // 10 - 0.333 of discount + 1.836 of VAT.
    expect(returnAmounts(invoice, { 1: 1 })).toEqual({ credit: 11.503, refund: 0 });
    expect(returnAmounts({ ...invoice, paidAmount: 35.51 }, { 1: 1 })).toEqual({ credit: 11.503, refund: 11.503 });
    // Partly paid: only what exceeds the new total.
    expect(returnAmounts({ ...invoice, paidAmount: 30 }, { 1: 1 })).toEqual({ credit: 11.503, refund: 5.993 });
  });

  it('credits all that is left, stamp duty included, with the last units', () => {
    const started = { ...invoice, creditedAmount: 11.503, items: [{ ...invoice.items[0], returnedQuantity: 1 }] };

    expect(returnAmounts(started, { 1: 2 })).toEqual({ credit: 24.007, refund: 0 });
  });

  it('gives back the VAT of the rate of the lines returned only', () => {
    // 2 x 10.000 at 19 % and 1 x 20.000 at 7 %, 4.000 off; same case as the API test.
    const mixed = {
      ...invoice, subtotal: 40, discount: 4, taxRate: null, taxAmount: 4.68, stampDuty: 1, totalAmount: 41.68,
      creditedAmount: 0, paidAmount: 41.68, refundedAmount: 0,
      taxes: [{ rate: 19, taxable: 18, taxAmount: 3.42 }, { rate: 7, taxable: 18, taxAmount: 1.26 }],
      items: [
        { ...invoice.items[0], id: 1, quantity: 2, unitPrice: 10, subtotal: 20, taxRate: 19, returnedQuantity: 0 },
        { ...invoice.items[0], id: 2, quantity: 1, unitPrice: 20, subtotal: 20, taxRate: 7, returnedQuantity: 0 }
      ]
    } as Invoice;

    expect(returnAmounts(mixed, { 2: 1 })).toEqual({ credit: 19.26, refund: 19.26 });
  });

  it('does not cancel an invoice that has a credit note', () => {
    expect(canCancelInvoice({ status: 'ISSUED', paymentStatus: 'UNPAID', creditedAmount: 5 })).toBeFalse();
  });

  it('allows cancelling an issued or overdue invoice without payment only', () => {
    expect(canCancelInvoice({ status: 'ISSUED', paymentStatus: 'UNPAID' })).toBeTrue();
    expect(canCancelInvoice({ status: 'ISSUED', paymentStatus: 'PARTIALLY_PAID' })).toBeFalse();
    expect(canCancelInvoice({ status: 'PAID', paymentStatus: 'PAID' })).toBeFalse();
    expect(canCancelInvoice({ status: 'CANCELLED', paymentStatus: 'UNPAID' })).toBeFalse();
  });

  it('formats today', () => {
    const today = new Date(2026, 9, 21);

    expect(todayIso(today)).toBe('2026-10-21');
  });
});
