import { registerLocaleData } from '@angular/common';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID, SimpleChange } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of, throwError } from 'rxjs';

import { CreditNote, Invoice } from '../../../core/models/invoice.models';
import { InvoiceService } from '../../../core/services/invoice.service';
import { SharedModule } from '../../../shared/shared.module';
import { InvoiceCreditNotesComponent } from './invoice-credit-notes.component';

registerLocaleData(localeFr);

describe('InvoiceCreditNotesComponent', () => {
  const note: CreditNote = {
    id: 1, creditNoteNumber: 'AV-2026-00001', invoiceId: 4, issueDate: '2026-12-20', reason: 'Abîmé', restocked: false,
    totalAmount: 11.9, refundAmount: 11.9, refundMethod: 'CASH', createdBy: 'm@t.tn',
    items: [{ productReference: 'K1', productName: 'Clavier', quantity: 1, subtotal: 10 }]
  };
  let service: jasmine.SpyObj<InvoiceService>;

  function create(creditedAmount: number): ComponentFixture<InvoiceCreditNotesComponent> {
    TestBed.configureTestingModule({
      declarations: [InvoiceCreditNotesComponent],
      imports: [SharedModule, NoopAnimationsModule],
      providers: [{ provide: InvoiceService, useValue: service }, { provide: LOCALE_ID, useValue: 'fr' }]
    });
    const fixture = TestBed.createComponent(InvoiceCreditNotesComponent);
    fixture.componentInstance.invoice = { id: 4, creditedAmount } as Invoice;
    fixture.componentInstance.ngOnChanges({ invoice: new SimpleChange(null, {}, true) });
    fixture.detectChanges();
    return fixture;
  }

  beforeEach(() => {
    service = jasmine.createSpyObj<InvoiceService>('InvoiceService', ['creditNotes', 'downloadCreditNotePdf']);
    service.creditNotes.and.returnValue(of([note]));
  });

  it('asks nothing for an invoice without credit note', () => {
    expect(create(0).nativeElement.textContent.trim()).toBe('');
    expect(service.creditNotes).not.toHaveBeenCalled();
  });

  it('lists the credit notes with the refund, and downloads the PDF', () => {
    service.downloadCreditNotePdf.and.returnValue(of(new Blob(['%PDF-'])));
    spyOn(HTMLAnchorElement.prototype, 'click');
    const element = create(11.9).nativeElement;

    for (const part of ['AV-2026-00001', '1 × Clavier', 'non remis en stock', 'espèces']) {
      expect(element.textContent).toContain(part);
    }
    element.querySelector('.pdf').click();
    expect(service.downloadCreditNotePdf).toHaveBeenCalledWith(4, 1);
  });

  it('offers to retry', () => {
    service.creditNotes.and.returnValue(throwError(() => new Error('down')));

    expect(create(11.9).nativeElement.querySelector('.error')).not.toBeNull();
  });
});
