import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of, throwError } from 'rxjs';

import { Delivery } from '../../../core/models/delivery.models';
import { DeliveryService } from '../../../core/services/delivery.service';
import { SharedModule } from '../../../shared/shared.module';
import { CompleteDeliveryDialogComponent } from './complete-delivery-dialog.component';

describe('CompleteDeliveryDialogComponent', () => {
  const delivery = { id: 9, orderNumber: 'ORD-2026-00007', customerName: 'Sami Trabelsi' } as Delivery;
  let service: jasmine.SpyObj<DeliveryService>;
  let dialogRef: { close: jasmine.Spy };
  let fixture: ComponentFixture<CompleteDeliveryDialogComponent>;

  beforeEach(() => {
    service = jasmine.createSpyObj<DeliveryService>('DeliveryService', ['complete']);
    dialogRef = { close: jasmine.createSpy('close') };
    TestBed.configureTestingModule({
      declarations: [CompleteDeliveryDialogComponent],
      imports: [SharedModule, NoopAnimationsModule],
      providers: [
        { provide: DeliveryService, useValue: service },
        { provide: MatDialogRef, useValue: dialogRef },
        { provide: MAT_DIALOG_DATA, useValue: delivery }
      ]
    });
    fixture = TestBed.createComponent(CompleteDeliveryDialogComponent);
    fixture.detectChanges();
  });

  it('asks who received the goods', () => {
    fixture.componentInstance.recipient.setValue('   ');
    fixture.componentInstance.submit();
    fixture.detectChanges();

    expect(service.complete).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Indiquez qui a reçu la marchandise.');
  });

  it('marks the delivery done and closes', () => {
    service.complete.and.returnValue(of(delivery));
    fixture.componentInstance.recipient.setValue(' Mme Trabelsi ');

    fixture.componentInstance.submit();

    expect(service.complete).toHaveBeenCalledWith(9, 'Mme Trabelsi');
    expect(dialogRef.close).toHaveBeenCalledWith(delivery);
  });

  it('keeps what was typed when the network fails', () => {
    service.complete.and.returnValue(throwError(() => new HttpErrorResponse({ status: 0 })));
    fixture.componentInstance.recipient.setValue('Sami');

    fixture.componentInstance.submit();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.form-error').textContent).toContain('Serveur injoignable');
    expect(fixture.componentInstance.recipient.value).toBe('Sami');
    expect(dialogRef.close).not.toHaveBeenCalled();
  });
});
