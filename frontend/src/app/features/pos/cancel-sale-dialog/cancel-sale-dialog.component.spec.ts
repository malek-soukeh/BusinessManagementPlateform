import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of, throwError } from 'rxjs';

import { Sale } from '../../../core/models/sale.models';
import { SaleService } from '../../../core/services/sale.service';
import { SharedModule } from '../../../shared/shared.module';
import { CancelSaleDialogComponent } from './cancel-sale-dialog.component';

describe('CancelSaleDialogComponent', () => {
  const sale = { id: 7, invoiceNumber: 'INV-1', totalAmount: 24.8, payments: [{ method: 'CASH', amount: 24.8, cashReceived: null, changeDue: null }] } as Sale;
  let service: jasmine.SpyObj<SaleService>;
  let dialogRef: { close: jasmine.Spy };
  let fixture: ComponentFixture<CancelSaleDialogComponent>;

  beforeEach(() => {
    service = jasmine.createSpyObj<SaleService>('SaleService', ['cancel']);
    dialogRef = { close: jasmine.createSpy('close') };
    TestBed.configureTestingModule({
      declarations: [CancelSaleDialogComponent],
      imports: [SharedModule, NoopAnimationsModule],
      providers: [
        { provide: SaleService, useValue: service },
        { provide: MatDialogRef, useValue: dialogRef },
        { provide: MAT_DIALOG_DATA, useValue: sale }
      ]
    });
    fixture = TestBed.createComponent(CancelSaleDialogComponent);
    fixture.detectChanges();
  });

  function submit(): void {
    (fixture.nativeElement.querySelector('button[type=submit]') as HTMLButtonElement).click();
    fixture.detectChanges();
  }

  it('needs a reason, then cancels', () => {
    expect(fixture.nativeElement.textContent).toContain('espèces');
    submit();
    expect(service.cancel).not.toHaveBeenCalled();

    service.cancel.and.returnValue(of(sale));
    fixture.componentInstance.reason.setValue(' Erreur ');
    submit();

    expect(service.cancel).toHaveBeenCalledOnceWith(7, 'Erreur');
    expect(dialogRef.close).toHaveBeenCalledWith(sale);
  });

  it('explains a refusal', () => {
    service.cancel.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 409, error: { code: 'SALE_ALREADY_CANCELLED', message: 'The sale is already cancelled: ORD-1' }
    })));
    fixture.componentInstance.reason.setValue('Erreur');
    submit();

    expect(fixture.nativeElement.querySelector('.form-error').textContent).toContain('déjà annulée');
    expect(dialogRef.close).not.toHaveBeenCalled();
  });
});
