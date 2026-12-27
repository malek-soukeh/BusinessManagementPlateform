import { registerLocaleData } from '@angular/common';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogModule } from '@angular/material/dialog';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { throwError } from 'rxjs';

import { Sale, SaleSettings } from '../../../core/models/sale.models';
import { InvoiceService } from '../../../core/services/invoice.service';
import { SharedModule } from '../../../shared/shared.module';
import { printReceipt } from './print-receipt';
import { ReceiptDialogComponent } from './receipt-dialog.component';

registerLocaleData(localeFr);

describe('ReceiptDialogComponent', () => {
  const settings: SaleSettings = {
    taxRate: 19, stampDuty: 1, maxDiscountRate: 10, companyName: 'TechDistrib', companyAddress: 'Tunis', companyPhone: null, companyTaxNumber: '123'
  };
  const sale: Sale = {
    id: 7, orderNumber: 'ORD-1', invoiceId: 9, invoiceNumber: 'INV-2026-00009', soldAt: '2026-12-19T10:00:00Z',
    cashierName: 'Rim Sassi', customerName: 'Client comptoir', walkIn: true, subtotal: 20, discount: 0, taxRate: 19, taxAmount: 3.8,
    stampDuty: 1, totalAmount: 24.8, payments: [{ method: 'CASH', amount: 24.8, cashReceived: 30, changeDue: 5.2 }], changeDue: 5.2, cancelled: false, cancelledAt: null, cancelReason: null, cancelApprovedBy: null,
    items: [{ productId: 4, productReference: 'A', productName: '<b>Huile</b>', quantity: 2, unitPrice: 10, discountRate: 0, subtotal: 20 }]
  };
  let invoices: jasmine.SpyObj<InvoiceService>;

  function create(changes: Partial<Sale> = {}, justSold = true): ComponentFixture<ReceiptDialogComponent> {
    invoices = jasmine.createSpyObj<InvoiceService>('InvoiceService', ['downloadPdf']);
    TestBed.configureTestingModule({
      declarations: [ReceiptDialogComponent],
      imports: [SharedModule, MatDialogModule, NoopAnimationsModule],
      providers: [
        { provide: MAT_DIALOG_DATA, useValue: { sale: { ...sale, ...changes }, settings, justSold } },
        { provide: InvoiceService, useValue: invoices },
        { provide: LOCALE_ID, useValue: 'fr' }
      ]
    });
    const fixture = TestBed.createComponent(ReceiptDialogComponent);
    fixture.detectChanges();
    return fixture;
  }

  const text = (fixture: ComponentFixture<ReceiptDialogComponent>) =>
    (fixture.nativeElement.textContent as string).replace(/\s+/g, ' ');

  it('shows the whole receipt, with the change', () => {
    const shown = text(create());

    for (const part of ['TechDistrib', 'MF 123', 'INV-2026-00009', 'Rim Sassi', '2 × 11,900', '23,800', 'Timbre fiscal',
      '24,800 TND', 'Espèces', '30,000', 'Monnaie rendue', 'Monnaie à rendre']) {
      expect(shown).toContain(part);
    }
    expect(shown).not.toContain('Client :');
  });

  it('shows the VAT of each rate, and each price with its own rate', () => {
    const shown = text(create({
      taxRate: null, taxAmount: 2.6,
      taxes: [{ rate: 19, taxable: 10, taxAmount: 1.9 }, { rate: 7, taxable: 10, taxAmount: 0.7 }],
      items: [
        { productId: 4, productReference: 'A', productName: 'Huile', quantity: 1, unitPrice: 10, discountRate: 0, subtotal: 10, taxRate: 19 },
        { productId: 5, productReference: 'B', productName: 'Pain', quantity: 1, unitPrice: 10, discountRate: 0, subtotal: 10, taxRate: 7 }
      ]
    }));

    for (const part of ['1 × 11,900', '1 × 10,700', 'TVA 19 % sur 10,000', '1,900', 'TVA 7 % sur 10,000', '0,700']) {
      expect(shown).toContain(part);
    }
  });

  it('offers the invoice of a named customer', () => {
    const fixture = create({ walkIn: false, customerName: 'Sami Trabelsi' }, false);
    invoices.downloadPdf.and.returnValue(throwError(() => new Error('down')));

    expect(text(fixture)).toContain('Client : Sami Trabelsi');
    expect(text(fixture)).not.toContain('Monnaie à rendre');
    fixture.nativeElement.querySelector('#invoice-pdf').click();
    fixture.detectChanges();

    expect(invoices.downloadPdf).toHaveBeenCalledWith(9);
    expect(fixture.nativeElement.querySelector('.form-error').textContent).toContain('pas pu être téléchargée');
  });

  it('prints the receipt alone, with its text kept as text', () => {
    const fixture = create();
    const append = document.body.appendChild.bind(document.body);
    let frame: HTMLIFrameElement | undefined;
    const print = jasmine.createSpy('print');
    spyOn(document.body, 'appendChild').and.callFake(<T extends Node>(node: T): T => {
      const added = append(node);
      frame = added as unknown as HTMLIFrameElement;
      (frame.contentWindow as Window).print = print;
      return added;
    });

    printReceipt(fixture.nativeElement.querySelector('.receipt'), document);

    const body = frame?.contentDocument?.body;
    expect(print).toHaveBeenCalledTimes(1);
    expect(body?.textContent).toContain('<b>Huile</b>');
    expect(body?.querySelector('b')).toBeNull();
    expect(body?.textContent).not.toContain('Vente suivante');
    frame?.remove();
  });
});
