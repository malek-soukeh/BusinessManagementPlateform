import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { environment } from '../../../environments/environment';
import { QuotePayload, isQuoteOutdated } from '../models/quote.models';
import { translateApiError } from '../utils/api-messages';
import { QuoteService } from './quote.service';

describe('QuoteService', () => {
  const url = `${environment.apiUrl}/quotes`;
  const payload: QuotePayload = {
    customerId: 3, validUntil: '2099-01-31', notes: null, items: [{ productId: 1, quantity: 2 }]
  };

  let service: QuoteService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    service = TestBed.inject(QuoteService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lists the quotes, newest first, with the filters', () => {
    service.list({ q: ' Acme ', status: 'SENT', customerId: 3, page: 1, size: 20 }).subscribe();

    const params = http.expectOne(req => req.url === url).request.params;
    expect(params.get('q')).toBe('Acme');
    expect(params.get('status')).toBe('SENT');
    expect(params.get('customerId')).toBe('3');
    expect(params.get('page')).toBe('1');
    expect(params.get('sort')).toBe('id,desc');
  });

  it('extends a quote', () => {
    service.extend(7, '2099-01-31').subscribe();

    expect(http.expectOne(`${url}/7/extend`).request.body).toEqual({ validUntil: '2099-01-31' });
  });

  it('leaves out the empty filters', () => {
    service.list({ q: ' ', status: '', customerId: null, page: 0, size: 10 }).subscribe();

    const params = http.expectOne(req => req.url === url).request.params;
    expect(params.has('q')).toBeFalse();
    expect(params.has('status')).toBeFalse();
    expect(params.has('customerId')).toBeFalse();
  });

  it('reads, creates, modifies, moves and converts a quote', () => {
    service.get(7).subscribe();
    expect(http.expectOne(`${url}/7`).request.method).toBe('GET');

    service.create(payload).subscribe();
    const created = http.expectOne(url);
    expect(created.request.method).toBe('POST');
    expect(created.request.body).toEqual(payload);

    service.update(7, payload).subscribe();
    expect(http.expectOne(`${url}/7`).request.method).toBe('PUT');

    service.changeStatus(7, 'ACCEPTED').subscribe();
    const moved = http.expectOne(`${url}/7/status`);
    expect(moved.request.method).toBe('PATCH');
    expect(moved.request.body).toEqual({ status: 'ACCEPTED' });

    service.convert(7).subscribe();
    expect(http.expectOne(`${url}/7/convert`).request.method).toBe('POST');
  });

  it('downloads the PDF of a quote as a file', () => {
    service.downloadPdf(7).subscribe();

    const request = http.expectOne(`${url}/7/pdf`);
    expect(request.request.responseType).toBe('blob');
    request.flush(new Blob(['%PDF-']));
  });
});

describe('quote rules', () => {
  it('keeps a quote valid until the end of its last day', () => {
    expect(isQuoteOutdated('2026-11-20', '2026-11-20')).toBeFalse();
    expect(isQuoteOutdated('2026-11-19', '2026-11-20')).toBeTrue();
  });

  it('translates the errors of the quotes', () => {
    expect(translateApiError('QUOTE_EXPIRED', 'Quote DEV-2026-00004 expired on 2026-11-15'))
      .toBe('Le devis DEV-2026-00004 a expiré le 15/11/2026 : préparez un nouveau devis.');
    expect(translateApiError('QUOTE_NOT_MODIFIABLE', 'Only DRAFT quotes can be modified, current status: SENT'))
      .toBe('Seul un devis en brouillon peut être modifié (statut actuel : envoyé).');
    expect(translateApiError('INVALID_QUOTE_TRANSITION', 'Cannot change quote status from DRAFT to ACCEPTED'))
      .toBe('Impossible de passer un devis de « brouillon » à « accepté ».');
    expect(translateApiError('QUOTE_NOT_CONVERTIBLE',
      'Only SENT or ACCEPTED quotes can be turned into an order, current status: REJECTED')).toContain('refusé');
    expect(translateApiError('DUPLICATE_QUOTE_PRODUCT', 'anything')).toContain('plusieurs fois dans le devis');
    expect(translateApiError('QUOTE_VALIDITY_BEFORE_ISSUE_DATE', 'anything')).toContain('date de validité');
  });

  it('does not take an order message for a quote one', () => {
    // Without code, the order rule must still be found from the message.
    expect(translateApiError(null, 'Only PENDING orders can be modified, current status: CONFIRMED'))
      .toContain('commandes en attente');
  });
});
