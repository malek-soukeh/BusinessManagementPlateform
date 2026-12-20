import { registerLocaleData } from '@angular/common';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of, throwError } from 'rxjs';

import { CreditNote, Invoice } from '../../../core/models/invoice.models';
import { InvoiceService } from '../../../core/services/invoice.service';
import { SharedModule } from '../../../shared/shared.module';
import { ReturnDialogComponent } from './return-dialog.component';

registerLocaleData(localeFr);

describe('ReturnDialogComponent', () => {
  const note = { id: 1, creditNoteNumber: 'AV-2026-00001' } as CreditNote;
  let service: jasmine.SpyObj<InvoiceService>;
  let dialogRef: { close: jasmine.Spy };
  let fixture: ComponentFixture<ReturnDialogComponent>;

  function create(paidAmount: number): void {
    const invoice = {
      id: 4, invoiceNumber: 'INV-1', customerName: 'Sami', subtotal: 30, discount: 0, taxAmount: 5.7, stampDuty: 1,
      totalAmount: 36.7, paidAmount, creditedAmount: 0, refundedAmount: 0,
      items: [
        { id: 1, productName: 'Clavier', productReference: 'K1', unitPrice: 10, quantity: 2, returnedQuantity: 0 },
        { id: 2, productName: 'Souris', productReference: 'S1', unitPrice: 10, quantity: 1, returnedQuantity: 0 }
      ]
    } as unknown as Invoice;
    TestBed.configureTestingModule({
      declarations: [ReturnDialogComponent],
      imports: [SharedModule, NoopAnimationsModule],
      providers: [
        { provide: InvoiceService, useValue: service },
        { provide: MatDialogRef, useValue: dialogRef },
        { provide: MAT_DIALOG_DATA, useValue: invoice },
        { provide: LOCALE_ID, useValue: 'fr' }
      ]
    });
    fixture = TestBed.createComponent(ReturnDialogComponent);
    fixture.detectChanges();
  }

  beforeEach(() => {
    service = jasmine.createSpyObj<InvoiceService>('InvoiceService', ['createCreditNote']);
    service.createCreditNote.and.returnValue(of(note));
    dialogRef = { close: jasmine.createSpy('close') };
  });

  const text = () => (fixture.nativeElement.textContent as string).replace(/\s+/g, ' ');
  function submit(): void {
    (fixture.nativeElement.querySelector('button[type=submit]') as HTMLButtonElement).click();
    fixture.detectChanges();
  }

  it('needs a reason and a quantity within what is left', () => {
    create(0);
    submit();
    fixture.componentInstance.form.controls.reason.setValue('Retour');
    submit();
    expect(text()).toContain('Indiquez la quantité rendue');

    fixture.componentInstance.lines[1].quantity.setValue(2);
    submit();
    expect(service.createCreditNote).not.toHaveBeenCalled();
  });

  it('lowers what an unpaid customer owes, without refund', () => {
    create(0);
    fixture.componentInstance.form.patchValue({ reason: ' Abîmé ', restock: false });
    fixture.componentInstance.lines[0].quantity.setValue(1);
    fixture.detectChanges();
    expect(text()).toContain('Avoir TTC11,900 TND');
    expect(text()).toContain('Rien à rembourser');
    submit();

    expect(service.createCreditNote).toHaveBeenCalledOnceWith(4, {
      reason: 'Abîmé', restock: false, refundMethod: null, items: [{ orderItemId: 1, quantity: 1 }]
    });
    expect(dialogRef.close).toHaveBeenCalledWith(note);
  });

  it('asks how a customer who paid is refunded', () => {
    create(36.7);
    fixture.componentInstance.form.controls.reason.setValue('Retour');
    (fixture.nativeElement.querySelector('#return-all') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.refund').textContent).toContain('36,700');
    submit();
    expect(text()).toContain('comment le client est remboursé');

    fixture.componentInstance.form.controls.refundMethod.setValue('CASH');
    submit();
    expect(service.createCreditNote.calls.mostRecent().args[1].refundMethod).toBe('CASH');
  });

  it('stays open when the API refuses', () => {
    service.createCreditNote.and.returnValue(throwError(() => new Error('down')));
    create(0);
    fixture.componentInstance.form.controls.reason.setValue('Retour');
    fixture.componentInstance.returnAll();
    submit();

    expect(text()).toContain('n\'a pas pu être enregistré');
    expect(dialogRef.close).not.toHaveBeenCalled();
  });
});
