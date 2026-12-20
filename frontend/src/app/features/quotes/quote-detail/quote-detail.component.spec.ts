import { registerLocaleData } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { RouterTestingModule } from '@angular/router/testing';
import { of, throwError } from 'rxjs';

import { Quote } from '../../../core/models/quote.models';
import { QuoteService } from '../../../core/services/quote.service';
import { SharedModule } from '../../../shared/shared.module';
import { QuoteDetailComponent } from './quote-detail.component';

registerLocaleData(localeFr);

describe('QuoteDetailComponent', () => {
  const quote = (changes: Partial<Quote> = {}): Quote => ({
    id: 7, quoteNumber: 'DEV-2026-00007', customerId: 3, customerName: 'Sami Trabelsi',
    issueDate: '2026-11-01', validUntil: '2099-12-01', status: 'SENT', totalAmount: 1000, taxRate: 19, taxAmount: 190,
    totalWithTax: 1190, notes: 'Livraison sous 10 jours.', orderId: null, orderNumber: null,
    createdBy: 'employee@techdistrib.tn', createdAt: '2026-11-01T09:30:00Z', updatedAt: '2026-11-01T09:30:00Z',
    items: [{ id: 1, productId: 4, productReference: 'LAP-001', productName: 'Portable Pro', quantity: 2, unitPrice: 500, subtotal: 1000 }],
    ...changes
  });

  let service: jasmine.SpyObj<QuoteService>;
  let dialog: { open: jasmine.Spy };
  let snackBar: { open: jasmine.Spy };
  let router: Router;

  function create(id = '7'): ComponentFixture<QuoteDetailComponent> {
    TestBed.configureTestingModule({
      declarations: [QuoteDetailComponent],
      imports: [SharedModule, NoopAnimationsModule, RouterTestingModule],
      providers: [
        { provide: QuoteService, useValue: service },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({ id }) } } },
        { provide: MatDialog, useValue: dialog },
        { provide: MatSnackBar, useValue: snackBar },
        { provide: LOCALE_ID, useValue: 'fr' }
      ]
    });
    router = TestBed.inject(Router);
    spyOn(router, 'navigate').and.resolveTo(true);
    const fixture = TestBed.createComponent(QuoteDetailComponent);
    fixture.detectChanges();
    return fixture;
  }

  const text = (fixture: ComponentFixture<QuoteDetailComponent>) =>
    (fixture.nativeElement.textContent as string).replace(/\s+/g, ' ');
  const buttons = (fixture: ComponentFixture<QuoteDetailComponent>) =>
    Array.from<HTMLButtonElement>(fixture.nativeElement.querySelectorAll('.actions button'))
      .map(button => (button.textContent ?? '').replace(/\s+/g, ' ').trim());

  beforeEach(() => {
    service = jasmine.createSpyObj<QuoteService>('QuoteService',
      ['list', 'get', 'create', 'update', 'changeStatus', 'convert', 'downloadPdf']);
    service.get.and.returnValue(of(quote()));
    dialog = { open: jasmine.createSpy('open').and.returnValue({ afterClosed: () => of(true) }) };
    snackBar = { open: jasmine.createSpy('open') };
  });

  it('shows the quote, its lines, its totals and its conditions', () => {
    const content = text(create());

    expect(service.get).toHaveBeenCalledWith(7);
    expect(content).toContain('DEV-2026-00007');
    expect(content).toContain('Envoyé');
    expect(content).toContain('Portable Pro');
    expect(content).toContain('TVA (19 %)');
    expect(content).toContain('1 190,000 TND');
    expect(content).toContain('Livraison sous 10 jours.');
  });

  it('offers the moves of each status', () => {
    expect(buttons(create())).toEqual(['thumb_up Accepté par le client', 'thumb_down Refusé par le client',
      'shopping_cart_checkout Transformer en commande']);

    TestBed.resetTestingModule();
    service.get.and.returnValue(of(quote({ status: 'DRAFT' })));
    const draft = create();
    expect(buttons(draft)).toEqual(['send Marquer envoyé']);
    expect(draft.nativeElement.querySelector('#edit-button')).not.toBeNull();

    TestBed.resetTestingModule();
    service.get.and.returnValue(of(quote({ status: 'ACCEPTED' })));
    expect(buttons(create())).toEqual(['shopping_cart_checkout Transformer en commande']);

    TestBed.resetTestingModule();
    service.get.and.returnValue(of(quote({ status: 'REJECTED' })));
    const rejected = create();
    expect(buttons(rejected)).toEqual([]);
    expect(text(rejected)).toContain('Le client a refusé ce devis.');
  });

  it('only lets an outdated quote be refused', () => {
    service.get.and.returnValue(of(quote({ validUntil: '2020-01-31' })));
    const fixture = create();

    expect(buttons(fixture)).toEqual(['event_repeat Prolonger', 'thumb_down Refusé par le client']);
    expect(text(fixture)).toContain('est dépassée');
  });

  it('opens an expired quote again with a new date, and offers a copy', () => {
    service.get.and.returnValue(of(quote({ status: 'EXPIRED', validUntil: '2020-01-31' })));
    dialog.open.and.returnValue({ afterClosed: () => of(quote()) });
    const fixture = create();
    expect(fixture.nativeElement.querySelector('#copy-button').getAttribute('href')).toBe('/quotes/new?copy=7');

    fixture.nativeElement.querySelector('#extend-button').click();
    fixture.detectChanges();

    expect(fixture.componentInstance.quote?.status).toBe('SENT');
    expect(fixture.nativeElement.querySelector('#extend-button')).toBeNull();
    expect(snackBar.open).toHaveBeenCalledWith('Devis DEV-2026-00007 prolongé.', 'OK', jasmine.any(Object));
  });

  it('still lets a quote accepted in time be turned into an order after its validity date', () => {
    service.get.and.returnValue(of(quote({ status: 'ACCEPTED', validUntil: '2020-01-31' })));
    const fixture = create();

    expect(buttons(fixture)).toEqual(['shopping_cart_checkout Transformer en commande']);
    expect(text(fixture)).not.toContain('est dépassée');
  });

  it('marks the quote sent after confirmation', () => {
    service.get.and.returnValue(of(quote({ status: 'DRAFT' })));
    service.changeStatus.and.returnValue(of(quote({ status: 'SENT' })));
    const fixture = create();

    fixture.componentInstance.changeStatus('SENT');
    fixture.detectChanges();

    expect(service.changeStatus).toHaveBeenCalledWith(7, 'SENT');
    expect(fixture.componentInstance.quote?.status).toBe('SENT');
    expect(snackBar.open).toHaveBeenCalledWith('Devis DEV-2026-00007 : envoyé.', 'OK', jasmine.any(Object));
  });

  it('does nothing when the confirmation is cancelled', () => {
    dialog.open.and.returnValue({ afterClosed: () => of(false) });
    const fixture = create();

    fixture.componentInstance.changeStatus('REJECTED');

    expect(service.changeStatus).not.toHaveBeenCalled();
  });

  it('turns the quote into an order and opens it', () => {
    service.convert.and.returnValue(of(quote({ status: 'CONVERTED', orderId: 12, orderNumber: 'ORD-2026-00012' })));
    const fixture = create();

    (fixture.nativeElement.querySelector('#convert-button') as HTMLButtonElement).click();

    expect(service.convert).toHaveBeenCalledWith(7);
    expect(snackBar.open).toHaveBeenCalledWith(
      'Commande ORD-2026-00012 créée à partir du devis DEV-2026-00007.', 'OK', jasmine.any(Object));
    expect(router.navigate).toHaveBeenCalledWith(['/orders', 12]);
  });

  it('shows why the order could not be made', () => {
    service.convert.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 409, error: { code: 'INSUFFICIENT_STOCK', message: 'Insufficient stock for LAP-001: available 1, requested 2' }
    })));
    const fixture = create();

    fixture.componentInstance.convert();
    fixture.detectChanges();

    expect(fixture.componentInstance.busy).toBeFalse();
    expect(text(fixture)).toContain('Stock insuffisant');
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('links a converted quote to its order', () => {
    service.get.and.returnValue(of(quote({ status: 'CONVERTED', orderId: 12, orderNumber: 'ORD-2026-00012' })));
    const fixture = create();

    const link = fixture.nativeElement.querySelector('.order-link') as HTMLAnchorElement;
    expect(link.textContent).toContain('ORD-2026-00012');
    expect(link.getAttribute('href')).toBe('/orders/12');
    expect(buttons(fixture)).toEqual([]);
  });

  it('downloads the PDF of the quote under its number', () => {
    const pdf = new Blob(['%PDF-'], { type: 'application/pdf' });
    service.downloadPdf.and.returnValue(of(pdf));
    spyOn(URL, 'createObjectURL').and.returnValue('blob:quote');
    let clicked: HTMLAnchorElement | null = null;
    spyOn(HTMLAnchorElement.prototype, 'click').and.callFake(function (this: HTMLAnchorElement) {
      clicked = this;
    });
    const fixture = create();

    (fixture.nativeElement.querySelector('#pdf-button') as HTMLButtonElement).click();

    expect(service.downloadPdf).toHaveBeenCalledWith(7);
    expect(clicked!.download).toBe('devis-DEV-2026-00007.pdf');
  });

  it('says when the quote does not exist or is not his', () => {
    service.get.and.returnValue(throwError(() => new HttpErrorResponse({ status: 404 })));

    expect(text(create())).toContain('Devis introuvable.');
  });
});
