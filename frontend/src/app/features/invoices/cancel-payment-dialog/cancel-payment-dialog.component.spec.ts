import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of, throwError } from 'rxjs';

import { Payment } from '../../../core/models/payment.models';
import { PaymentService } from '../../../core/services/payment.service';
import { SharedModule } from '../../../shared/shared.module';
import { CancelPaymentDialogComponent } from './cancel-payment-dialog.component';

describe('CancelPaymentDialogComponent', () => {
  const payment = { id: 9, invoiceId: 4, invoiceNumber: 'INV-1', amount: 200, method: 'CASH' } as Payment;
  let service: jasmine.SpyObj<PaymentService>;
  let dialogRef: { close: jasmine.Spy };
  let fixture: ComponentFixture<CancelPaymentDialogComponent>;

  beforeEach(() => {
    service = jasmine.createSpyObj<PaymentService>('PaymentService', ['cancel']);
    dialogRef = { close: jasmine.createSpy('close') };
    TestBed.configureTestingModule({
      declarations: [CancelPaymentDialogComponent],
      imports: [SharedModule, NoopAnimationsModule],
      providers: [
        { provide: PaymentService, useValue: service },
        { provide: MatDialogRef, useValue: dialogRef },
        { provide: MAT_DIALOG_DATA, useValue: payment }
      ]
    });
    fixture = TestBed.createComponent(CancelPaymentDialogComponent);
    fixture.detectChanges();
  });

  function submit(): void {
    (fixture.nativeElement.querySelector('button[type=submit]') as HTMLButtonElement).click();
    fixture.detectChanges();
  }

  it('needs a reason, then cancels', () => {
    submit();
    expect(service.cancel).not.toHaveBeenCalled();

    service.cancel.and.returnValue(of(payment));
    fixture.componentInstance.reason.setValue(' Mauvais montant ');
    submit();

    expect(service.cancel).toHaveBeenCalledOnceWith(4, 9, 'Mauvais montant');
    expect(dialogRef.close).toHaveBeenCalledWith(payment);
  });

  it('says what to do for a sale at the counter', () => {
    service.cancel.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 409, error: { code: 'PAYMENT_OF_COUNTER_SALE', message: 'The payment of a counter sale cannot be cancelled' }
    })));
    fixture.componentInstance.reason.setValue('Erreur');
    submit();

    expect(fixture.nativeElement.querySelector('.form-error').textContent).toContain('annulez la vente');
    expect(dialogRef.close).not.toHaveBeenCalled();
  });
});
