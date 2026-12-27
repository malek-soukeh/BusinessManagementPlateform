import { registerLocaleData } from '@angular/common';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of } from 'rxjs';

import { CashHandover, CourierCash } from '../../../core/models/courier-cash.models';
import { CourierCashService } from '../../../core/services/courier-cash.service';
import { SharedModule } from '../../../shared/shared.module';
import { HandoverDialogComponent } from './handover-dialog.component';

registerLocaleData(localeFr);

describe('HandoverDialogComponent', () => {
  const cash: CourierCash = { courierId: 6, courierName: 'Nabil Mejri', cashAmount: 80, checkCount: 1, checkAmount: 50, items: [] };
  let service: jasmine.SpyObj<CourierCashService>;
  let dialogRef: { close: jasmine.Spy };
  let fixture: ComponentFixture<HandoverDialogComponent>;

  beforeEach(() => {
    service = jasmine.createSpyObj<CourierCashService>('CourierCashService', ['handOver']);
    service.handOver.and.returnValue(of({} as CashHandover));
    dialogRef = { close: jasmine.createSpy('close') };
    TestBed.configureTestingModule({
      declarations: [HandoverDialogComponent],
      imports: [SharedModule, NoopAnimationsModule],
      providers: [
        { provide: CourierCashService, useValue: service },
        { provide: MatDialogRef, useValue: dialogRef },
        { provide: MAT_DIALOG_DATA, useValue: cash },
        { provide: LOCALE_ID, useValue: 'fr' }
      ]
    });
    fixture = TestBed.createComponent(HandoverDialogComponent);
    fixture.detectChanges();
  });

  const text = () => (fixture.nativeElement.textContent as string).replace(/\s+/g, ' ');
  function submit(): void {
    (fixture.nativeElement.querySelector('button[type=submit]') as HTMLButtonElement).click();
    fixture.detectChanges();
  }

  it('receives the cash expected and the cheques', () => {
    const expected = (fixture.nativeElement.querySelector('.expected').textContent as string).replace(/\s+/g, ' ');
    expect(expected).toContain('80,000 TND');
    expect(expected).toContain('1 · 50,000 TND');

    submit();

    expect(service.handOver).toHaveBeenCalledOnceWith(6, { expectedCash: 80, receivedCash: 80, note: null });
    expect(dialogRef.close).toHaveBeenCalledWith(true);
  });

  it('needs a note to explain a difference', () => {
    fixture.componentInstance.received.setValue(79);
    fixture.detectChanges();
    expect(text()).toContain('Écart : -1,000 TND');

    submit();
    expect(service.handOver).not.toHaveBeenCalled();
    expect(text()).toContain('Expliquez l\'écart.');

    fixture.componentInstance.note.setValue(' Manque 1 DT ');
    submit();
    expect(service.handOver).toHaveBeenCalledOnceWith(6, { expectedCash: 80, receivedCash: 79, note: 'Manque 1 DT' });
  });
});
