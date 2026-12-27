import { registerLocaleData } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed, discardPeriodicTasks, fakeAsync, tick } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { RouterTestingModule } from '@angular/router/testing';
import { of, throwError } from 'rxjs';

import { Role } from '../../../core/models/auth.models';
import { Delivery } from '../../../core/models/delivery.models';
import { Invoice } from '../../../core/models/invoice.models';
import { CourierCashService } from '../../../core/services/courier-cash.service';
import { Page } from '../../../core/models/page.models';
import { AuthService } from '../../../core/services/auth.service';
import { DeliveryService } from '../../../core/services/delivery.service';
import { SharedModule } from '../../../shared/shared.module';
import { DeliveryListComponent, REFRESH_MS } from './delivery-list.component';

registerLocaleData(localeFr);

describe('DeliveryListComponent', () => {
  const delivery = (changes: Partial<Delivery> = {}): Delivery => ({
    id: 9, orderId: 7, orderNumber: 'ORD-2026-00007', status: 'CONFIRMED', customerName: 'Sami Trabelsi',
    customerCompany: 'Acme', address: '12 rue de Marseille, Tunis', phone: '98765432', plannedDate: '2099-01-02',
    note: 'Appeler avant', courierId: 6, courierName: 'Nabil Mejri', startedAt: null, deliveredAt: null,
    recipientName: null, failedAttempts: 0, failedAt: null, failureReason: null, failureNote: null, items: [{ productReference: 'PC001', productName: 'Portable', quantity: 2 }], ...changes
  });
  const page = (content: Delivery[]): Page<Delivery> =>
    ({ content, page: 0, size: 20, totalElements: content.length, totalPages: 1 });

  let service: jasmine.SpyObj<DeliveryService>;
  let dialog: { open: jasmine.Spy };
  let cashService: jasmine.SpyObj<CourierCashService>;
  let snackBar: { open: jasmine.Spy };

  function create(role: Role = 'COURIER'): ComponentFixture<DeliveryListComponent> {
    TestBed.configureTestingModule({
      declarations: [DeliveryListComponent],
      imports: [SharedModule, NoopAnimationsModule, RouterTestingModule],
      providers: [
        { provide: DeliveryService, useValue: service },
        { provide: CourierCashService, useValue: cashService },
        { provide: AuthService, useValue: { hasAnyRole: (roles: Role[]) => roles.includes(role) } },
        { provide: MatDialog, useValue: dialog },
        { provide: MatSnackBar, useValue: snackBar },
        { provide: LOCALE_ID, useValue: 'fr' }
      ]
    });
    const fixture = TestBed.createComponent(DeliveryListComponent);
    fixture.detectChanges();
    return fixture;
  }

  const text = (fixture: ComponentFixture<DeliveryListComponent>) =>
    (fixture.nativeElement.textContent as string).replace(/\s+/g, ' ');
  const query = (fixture: ComponentFixture<DeliveryListComponent>, selector: string) =>
    fixture.nativeElement.querySelector(selector) as HTMLElement | null;

  beforeEach(() => {
    service = jasmine.createSpyObj<DeliveryService>('DeliveryService', ['list', 'start', 'complete', 'invoice', 'createCreditNote', 'refuse']);
    service.list.and.returnValue(of(page([delivery()])));
    service.start.and.returnValue(of(delivery({ status: 'SHIPPED' })));
    cashService = jasmine.createSpyObj<CourierCashService>('CourierCashService', ['mine']);
    cashService.mine.and.returnValue(of({ courierId: 6, courierName: 'Nabil', cashAmount: 0, checkCount: 0, checkAmount: 0, items: [] }));
    dialog = { open: jasmine.createSpy('open').and.returnValue({ afterClosed: () => of(true) }) };
    snackBar = { open: jasmine.createSpy('open') };
  });

  it('gives a courier what he needs to deliver', () => {
    const fixture = create();

    expect(service.list).toHaveBeenCalledOnceWith(false, 0, 20);
    expect(text(fixture)).toContain('Mes livraisons');
    expect(text(fixture)).toContain('Sami Trabelsi');
    expect(text(fixture)).toContain('12 rue de Marseille, Tunis');
    expect(text(fixture)).toContain('2 × Portable');
    expect(text(fixture)).toContain('Appeler avant');
    expect(query(fixture, '.phone')?.getAttribute('href')).toBe('tel:98765432');
    expect(query(fixture, '.late')).toBeNull();
    // An order page is closed to him.
    expect(query(fixture, 'a.number')).toBeNull();
  });

  it('marks the departure after confirmation, then reads the list again', () => {
    const fixture = create();

    query(fixture, '.start')?.click();

    expect(service.start).toHaveBeenCalledWith(9);
    expect(snackBar.open).toHaveBeenCalledWith('Commande ORD-2026-00007 : en route.', 'OK', jasmine.anything());
    expect(service.list).toHaveBeenCalledTimes(2);
    expect(fixture.componentInstance.busyId).toBeNull();
  });

  it('does not leave without confirmation', () => {
    dialog.open.and.returnValue({ afterClosed: () => of(false) });

    query(create(), '.start')?.click();

    expect(service.start).not.toHaveBeenCalled();
  });

  it('offers to mark delivered once on the way only', () => {
    service.list.and.returnValue(of(page([delivery({ status: 'SHIPPED' })])));
    service.list.and.returnValue(of(page([delivery({ status: 'SHIPPED', amountDue: 239 })])));
    dialog.open.and.returnValue({ afterClosed: () => of(true) });
    const fixture = create();

    expect(query(fixture, '.start')).toBeNull();
    expect(query(fixture, '.due')?.textContent).toContain('239,000 TND');
    query(fixture, '.complete')?.click();
    const data = dialog.open.calls.mostRecent().args[1].data;
    expect(data.collect).toBeTrue();
    data.send('Sami', 'CASH');
    expect(service.complete).toHaveBeenCalledWith(9, 'Sami', 'CASH');

    expect(snackBar.open).toHaveBeenCalledWith('Commande ORD-2026-00007 : livrée.', 'OK', jasmine.anything());
  });

  it('lets the courier record a return on a delivered order', () => {
    service.list.and.returnValue(of(page([delivery({ status: 'DELIVERED' })])));
    service.invoice.and.returnValue(of({ id: 4 } as Invoice));
    dialog.open.and.returnValue({ afterClosed: () => of({ creditNoteNumber: 'AV-2026-00001' }) });
    const fixture = create();

    query(fixture, '.return')?.click();
    dialog.open.calls.mostRecent().args[1].data.send({ reason: 'Abîmé', restock: true, refundMethod: null, items: [] });

    expect(service.invoice).toHaveBeenCalledWith(9);
    expect(service.createCreditNote).toHaveBeenCalledWith(9, jasmine.objectContaining({ reason: 'Abîmé' }));
    expect(snackBar.open).toHaveBeenCalledWith('Retour enregistré : avoir AV-2026-00001.', 'OK', jasmine.anything());
  });

  it('says why the invoice of a delivery cannot be read', () => {
    service.list.and.returnValue(of(page([delivery({ status: 'DELIVERED' })])));
    service.invoice.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 409, error: { code: 'DELIVERY_NOT_INVOICED', message: 'The order ORD-2026-00007 has no invoice' }
    })));
    const fixture = create();

    query(fixture, '.return')?.click();
    fixture.detectChanges();

    expect(query(fixture, '.action-error')?.textContent).toContain('demandez au responsable');
    expect(dialog.open).not.toHaveBeenCalled();
  });

  it('shows the courier what he must hand over', () => {
    cashService.mine.and.returnValue(of({ courierId: 6, courierName: 'Nabil', cashAmount: 80, checkCount: 1, checkAmount: 50,
      items: [{ kind: 'PAYMENT', id: 1, date: null, orderNumber: 'ORD-1', invoiceNumber: 'INV-1', customerName: 'Sami',
        method: 'CASH', amount: 80 }] }));

    expect(query(create(), '.held')?.textContent).toContain('80,000 TND en espèces · 1 chèque(s) de 50,000 TND');
  });

  it('lets a manager open the cash of the couriers', () => {
    const fixture = create('MANAGER');

    expect(query(fixture, '#cash-link')?.getAttribute('href')).toBe('/deliveries/cash');
    expect(cashService.mine).not.toHaveBeenCalled();
  });

  it('records a partial refusal on the way', () => {
    service.list.and.returnValue(of(page([delivery({ status: 'SHIPPED' })])));
    dialog.open.and.returnValue({ afterClosed: () => of(delivery({ status: 'SHIPPED' })) });
    const fixture = create();

    query(fixture, '.refuse')?.click();

    expect(snackBar.open).toHaveBeenCalledWith(
      'Commande ORD-2026-00007 : refus enregistré, rapportez les articles refusés.', 'OK', jasmine.anything());
  });

  it('reports a failed delivery, then shows why it waits', () => {
    service.list.and.returnValue(of(page([delivery({ status: 'SHIPPED' })])));
    const fixture = create();
    dialog.open.and.returnValue({ afterClosed: () => of(true) });
    service.list.and.returnValue(of(page([
      delivery({ failedAttempts: 1, failedAt: '2026-12-19T10:00:00Z', failureReason: 'REFUSED', failureNote: 'Trop tard' })
    ])));

    query(fixture, '.fail')?.click();
    fixture.detectChanges();

    expect(snackBar.open).toHaveBeenCalledWith('Commande ORD-2026-00007 : échec signalé.', 'OK', jasmine.anything());
    expect(query(fixture, '.failure')?.textContent).toContain('Marchandise refusée');
    expect(query(fixture, '.failure')?.textContent).toContain('Trop tard');
    expect(query(fixture, '.start')).not.toBeNull();
  });

  it('explains a refusal and lets the courier try again', () => {
    service.start.and.returnValue(throwError(() => new HttpErrorResponse({ status: 0 })));
    const fixture = create();

    query(fixture, '.start')?.click();
    fixture.detectChanges();

    expect(query(fixture, '.action-error')?.textContent).toContain('Serveur injoignable');
    expect(fixture.componentInstance.busyId).toBeNull();
  });

  it('lets a manager follow every delivery without moving them', () => {
    const fixture = create('MANAGER');

    expect(text(fixture)).toContain('Nabil Mejri');
    expect(query(fixture, 'a.number')?.getAttribute('href')).toBe('/orders/7');
    expect(query(fixture, '.action')).toBeNull();
  });

  it('shows the deliveries done, with who received them', () => {
    const fixture = create();
    service.list.and.returnValue(of(page([
      delivery({ status: 'DELIVERED', deliveredAt: '2026-12-19T10:00:00Z', recipientName: 'Mme Trabelsi' })
    ])));

    query(fixture, '#show-done')?.click();
    fixture.detectChanges();

    expect(service.list).toHaveBeenCalledWith(true, 0, 20);
    expect(text(fixture)).toContain('reçue par Mme Trabelsi');
    expect(query(fixture, '.action')).toBeNull();
  });

  it('flags a late delivery', () => {
    service.list.and.returnValue(of(page([delivery({ plannedDate: '2020-01-31' })])));

    expect(query(create(), '.late')).not.toBeNull();
  });

  it('says when there is nothing to deliver, or when the list cannot be read', () => {
    service.list.and.returnValue(of(page([])));
    expect(text(create())).toContain('Aucune livraison à faire.');

    TestBed.resetTestingModule();
    service.list.and.returnValue(throwError(() => new HttpErrorResponse({ status: 0 })));
    expect(query(create(), '.error-panel')?.textContent).toContain('Serveur injoignable');
  });

  it('finds the new deliveries by itself, and keeps the cards when the network fails', fakeAsync(() => {
    const fixture = create();
    spyOnProperty(document, 'hidden').and.returnValue(false);

    service.list.and.returnValue(of(page([delivery(), delivery({ id: 10, orderNumber: 'ORD-2026-00010' })])));
    tick(REFRESH_MS);
    fixture.detectChanges();
    expect(text(fixture)).toContain('ORD-2026-00010');

    service.list.and.returnValue(throwError(() => new HttpErrorResponse({ status: 0 })));
    tick(REFRESH_MS);
    fixture.detectChanges();
    expect(text(fixture)).toContain('ORD-2026-00010');
    expect(query(fixture, '.error-panel')).toBeNull();

    fixture.destroy();
    discardPeriodicTasks();
  }));
});
