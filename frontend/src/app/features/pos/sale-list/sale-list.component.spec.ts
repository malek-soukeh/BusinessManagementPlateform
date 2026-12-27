import { registerLocaleData } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { RouterTestingModule } from '@angular/router/testing';
import { of, throwError } from 'rxjs';

import { Role } from '../../../core/models/auth.models';
import { DaySales, Sale, SaleSettings } from '../../../core/models/sale.models';
import { AuthService } from '../../../core/services/auth.service';
import { SaleService } from '../../../core/services/sale.service';
import { SharedModule } from '../../../shared/shared.module';
import { SaleListComponent } from './sale-list.component';

registerLocaleData(localeFr);

describe('SaleListComponent', () => {
  const sale = {
    id: 7, invoiceId: 9, invoiceNumber: 'INV-2026-00009', soldAt: '2026-12-19T10:00:00Z', cashierName: 'Rim Sassi',
    customerName: 'Client comptoir', walkIn: true, totalAmount: 24.8, payments: [{ method: 'CARD', amount: 24.8, cashReceived: null, changeDue: null }], items: []
  } as unknown as Sale;
  const settings = { taxRate: 19, stampDuty: 1 } as SaleSettings;
  const day: DaySales = {
    date: '2026-12-19', salesCount: 12, cancelledCount: 1, totalAmount: 486.25,
    cashiers: [
      { cashierId: 7, cashierName: 'Rim Sassi', salesCount: 8, cancelledCount: 1, totalAmount: 312.5 },
      { cashierId: 8, cashierName: 'Ali Ben Salah', salesCount: 4, cancelledCount: 0, totalAmount: 173.75 }
    ]
  };
  let service: jasmine.SpyObj<SaleService>;
  let dialog: { open: jasmine.Spy };

  function create(role: Role): ComponentFixture<SaleListComponent> {
    TestBed.configureTestingModule({
      declarations: [SaleListComponent],
      imports: [SharedModule, NoopAnimationsModule, RouterTestingModule],
      providers: [
        { provide: SaleService, useValue: service },
        { provide: AuthService, useValue: { hasAnyRole: (roles: Role[]) => roles.includes(role) } },
        { provide: MatDialog, useValue: dialog },
        { provide: LOCALE_ID, useValue: 'fr' }
      ]
    });
    const fixture = TestBed.createComponent(SaleListComponent);
    fixture.detectChanges();
    return fixture;
  }

  beforeEach(() => {
    service = jasmine.createSpyObj<SaleService>('SaleService', ['list', 'settings', 'day']);
    service.day.and.returnValue(of(day));
    service.list.and.returnValue(of({ content: [sale], page: 0, size: 20, totalElements: 1, totalPages: 1 }));
    service.settings.and.returnValue(of(settings));
    dialog = { open: jasmine.createSpy('open') };
  });

  it('shows a cashier his sales, without a link to the invoices', () => {
    const element = create('CASHIER').nativeElement;

    expect(element.textContent).toContain('Mes ventes');
    expect(element.textContent).toContain('24,800 TND');
    expect(element.textContent).toContain('Carte bancaire');
    expect(element.querySelector('a[href="/invoices/9"]')).toBeNull();
    expect(element.textContent).not.toContain('Rim Sassi');
  });

  it('shows a manager who sold, and the invoice', () => {
    const element = create('MANAGER').nativeElement;

    expect(element.textContent).toContain('Rim Sassi');
    expect(element.querySelector('a[href="/invoices/9"]')).not.toBeNull();
  });

  it('lets a manager cancel any sale, a cashier only his sales of today', () => {
    expect(create('CASHIER').nativeElement.querySelector('.cancel-button')).toBeNull();

    TestBed.resetTestingModule();
    const fixture = create('MANAGER');
    dialog.open.and.returnValue({ afterClosed: () => of({ ...sale, cancelled: true, cancelReason: 'Erreur' }) });
    fixture.nativeElement.querySelector('.cancel-button').click();
    fixture.detectChanges();

    expect(dialog.open.calls.mostRecent().args[1].data).toEqual(sale);
    expect(fixture.nativeElement.textContent).toContain('Annulée');
    expect(fixture.nativeElement.querySelector('.cancel-button')).toBeNull();
  });

  it('shows the cancel button to a cashier for a sale of today', () => {
    const todaySale = { ...sale, soldAt: new Date().toISOString() } as Sale;
    service.list.and.returnValue(of({ content: [todaySale], page: 0, size: 20, totalElements: 1, totalPages: 1 }));
    dialog.open.and.returnValue({ afterClosed: () => of({ ...todaySale, cancelled: true, cancelApprovedBy: 'Sami Ben Ali' }) });
    const fixture = create('CASHIER');

    fixture.nativeElement.querySelector('.cancel-button').click();
    fixture.detectChanges();

    expect(dialog.open.calls.mostRecent().args[1].data).toEqual(todaySale);
    expect(service.day).toHaveBeenCalledTimes(2);
  });

  it('shows a cashier the cash he must have, for today only', () => {
    service.day.and.returnValue(of({ ...day, cashiers: [day.cashiers[0]], salesCount: 8, totalAmount: 312.5 }));
    const element = create('CASHIER').nativeElement;

    expect(service.day).toHaveBeenCalledWith(undefined);
    expect(element.querySelector('#day-date')).toBeNull();
    expect(element.querySelector('.day-card').textContent).toContain('Espèces à avoir en caisse');
    expect(element.querySelector('.day-card').textContent).toContain('312,500 TND');
    expect(element.querySelector('.day-table')).toBeNull();
  });

  it('shows a manager the day by cashier, and another day when asked', () => {
    const fixture = create('MANAGER');
    const card = fixture.nativeElement.querySelector('.day-card') as HTMLElement;

    expect(card.textContent).toContain('486,250 TND');
    const rows = Array.from(card.querySelectorAll('.day-table tbody tr'))
      .map(row => Array.from(row.querySelectorAll('td')).map(cell => cell.textContent?.trim()));
    expect(rows).toEqual([['Rim Sassi', '8', '1', '312,500 TND'], ['Ali Ben Salah', '4', '0', '173,750 TND']]);

    const input = card.querySelector('#day-date') as HTMLInputElement;
    input.value = '2026-12-18';
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    expect(service.day).toHaveBeenCalledWith('2026-12-18');
  });

  it('opens the receipt again', () => {
    create('CASHIER').nativeElement.querySelector('.receipt-button').click();

    expect(dialog.open.calls.mostRecent().args[1].data).toEqual({ sale, settings, justSold: false });
  });

  it('says when the sales cannot be read', () => {
    service.list.and.returnValue(throwError(() => new HttpErrorResponse({ status: 0 })));

    expect(create('CASHIER').nativeElement.querySelector('.error-panel').textContent).toContain('Serveur injoignable');
  });
});
