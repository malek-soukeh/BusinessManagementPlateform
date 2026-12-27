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
import { Sale, SaleSettings } from '../../../core/models/sale.models';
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
    service = jasmine.createSpyObj<SaleService>('SaleService', ['list', 'settings']);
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

  it('lets a manager cancel a sale, not a cashier', () => {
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

  it('opens the receipt again', () => {
    create('CASHIER').nativeElement.querySelector('.receipt-button').click();

    expect(dialog.open.calls.mostRecent().args[1].data).toEqual({ sale, settings, justSold: false });
  });

  it('says when the sales cannot be read', () => {
    service.list.and.returnValue(throwError(() => new HttpErrorResponse({ status: 0 })));

    expect(create('CASHIER').nativeElement.querySelector('.error-panel').textContent).toContain('Serveur injoignable');
  });
});
