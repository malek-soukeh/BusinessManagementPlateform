import { registerLocaleData } from '@angular/common';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { RouterTestingModule } from '@angular/router/testing';
import { of } from 'rxjs';

import { CashHandover, CourierCash } from '../../../core/models/courier-cash.models';
import { CourierCashService } from '../../../core/services/courier-cash.service';
import { SharedModule } from '../../../shared/shared.module';
import { CourierCashComponent } from './courier-cash.component';

registerLocaleData(localeFr);

describe('CourierCashComponent', () => {
  const cash: CourierCash = {
    courierId: 6, courierName: 'Nabil Mejri', cashAmount: 80, checkCount: 1, checkAmount: 50,
    items: [
      { kind: 'PAYMENT', id: 1, date: '2026-12-21T09:00:00Z', orderNumber: 'ORD-1', invoiceNumber: 'INV-1',
        customerName: 'Sami Trabelsi', method: 'CASH', amount: 100 },
      { kind: 'REFUND', id: 3, date: '2026-12-21T10:00:00Z', orderNumber: 'ORD-1', invoiceNumber: 'INV-1',
        customerName: 'Sami Trabelsi', method: 'CASH', amount: -20 }
    ]
  };
  const handover = {
    id: 1, courierId: 6, courierName: 'Nabil Mejri', receivedBy: 'Sonia Manager', handedAt: '2026-12-20T17:00:00Z',
    expectedCash: 80, receivedCash: 79, difference: -1, checkCount: 0, checkAmount: 0, note: 'Manque 1 DT'
  } as CashHandover;
  let service: jasmine.SpyObj<CourierCashService>;
  let dialog: { open: jasmine.Spy };
  let snackBar: { open: jasmine.Spy };

  function create(): ComponentFixture<CourierCashComponent> {
    TestBed.configureTestingModule({
      declarations: [CourierCashComponent],
      imports: [SharedModule, NoopAnimationsModule, RouterTestingModule],
      providers: [
        { provide: CourierCashService, useValue: service },
        { provide: MatDialog, useValue: dialog },
        { provide: MatSnackBar, useValue: snackBar },
        { provide: LOCALE_ID, useValue: 'fr' }
      ]
    });
    const fixture = TestBed.createComponent(CourierCashComponent);
    fixture.detectChanges();
    return fixture;
  }

  beforeEach(() => {
    service = jasmine.createSpyObj<CourierCashService>('CourierCashService', ['pending', 'history']);
    service.pending.and.returnValue(of([cash]));
    service.history.and.returnValue(of({ content: [handover], totalElements: 1, totalPages: 1, page: 0, size: 20 }));
    dialog = { open: jasmine.createSpy('open').and.returnValue({ afterClosed: () => of(true) }) };
    snackBar = { open: jasmine.createSpy('open') };
  });

  const text = (fixture: ComponentFixture<CourierCashComponent>) =>
    (fixture.nativeElement.textContent as string).replace(/\s+/g, ' ');

  it('shows what each courier holds, refunds included, and the handovers received', () => {
    const fixture = create();

    expect(text(fixture)).toContain('80,000 TND en espèces · 1 chèque(s) de 50,000 TND');
    expect(text(fixture)).toContain('Remboursement (espèces)');
    expect(fixture.nativeElement.querySelector('.gap').textContent).toContain('Manque 1 DT');
  });

  it('receives a handover, then reads everything again', () => {
    const fixture = create();

    fixture.nativeElement.querySelector('.receive').click();

    expect(dialog.open.calls.mostRecent().args[1].data).toBe(cash);
    expect(snackBar.open).toHaveBeenCalledWith('Remise de Nabil Mejri reçue.', 'OK', jasmine.anything());
    expect(service.pending).toHaveBeenCalledTimes(2);
  });

  it('says when nothing is to collect', () => {
    service.pending.and.returnValue(of([]));

    expect(text(create())).toContain('Aucun encaissement à récupérer.');
  });
});
