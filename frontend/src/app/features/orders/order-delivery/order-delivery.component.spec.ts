import { SimpleChange } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of, throwError } from 'rxjs';

import { Delivery } from '../../../core/models/delivery.models';
import { Order, OrderStatus } from '../../../core/models/order.models';
import { DeliveryService } from '../../../core/services/delivery.service';
import { SharedModule } from '../../../shared/shared.module';
import { OrderDeliveryComponent } from './order-delivery.component';

describe('OrderDeliveryComponent', () => {
  const delivery = { id: 9, courierName: 'Nabil Mejri', address: 'Tunis', items: [] } as unknown as Delivery;
  let service: jasmine.SpyObj<DeliveryService>;
  let dialog: { open: jasmine.Spy };
  let snackBar: { open: jasmine.Spy };

  function create(status: OrderStatus = 'CONFIRMED', canManage = true): ComponentFixture<OrderDeliveryComponent> {
    TestBed.configureTestingModule({
      declarations: [OrderDeliveryComponent],
      imports: [SharedModule, NoopAnimationsModule],
      providers: [
        { provide: DeliveryService, useValue: service },
        { provide: MatDialog, useValue: dialog },
        { provide: MatSnackBar, useValue: snackBar }
      ]
    });
    const fixture = TestBed.createComponent(OrderDeliveryComponent);
    fixture.componentInstance.order = { id: 7, customerId: 3, status } as Order;
    fixture.componentInstance.canManage = canManage;
    fixture.componentInstance.ngOnChanges({ order: new SimpleChange(null, {}, true) });
    fixture.detectChanges();
    return fixture;
  }

  const button = (fixture: ComponentFixture<OrderDeliveryComponent>) =>
    fixture.nativeElement.querySelector('#assign-button') as HTMLButtonElement | null;

  beforeEach(() => {
    service = jasmine.createSpyObj<DeliveryService>('DeliveryService', ['findByOrder', 'failByManager']);
    service.findByOrder.and.returnValue(of(null));
    dialog = { open: jasmine.createSpy('open').and.returnValue({ afterClosed: () => of(delivery) }) };
    snackBar = { open: jasmine.createSpy('open') };
  });

  it('lets a manager choose a courier, then shows him', () => {
    const fixture = create();
    expect(fixture.nativeElement.textContent).toContain('Aucun livreur');

    button(fixture)?.click();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.courier').textContent).toContain('Nabil Mejri');
    expect(button(fixture)?.textContent).toContain('Modifier');
    expect(snackBar.open).toHaveBeenCalledWith('Livraison confiée à Nabil Mejri.', 'OK', jasmine.anything());
  });

  it('offers nothing to an employee, nor on a delivered order', () => {
    expect(button(create('CONFIRMED', false))).toBeNull();

    TestBed.resetTestingModule();
    service.findByOrder.and.returnValue(of(delivery));
    const done = create('DELIVERED');
    expect(button(done)).toBeNull();
    expect(done.nativeElement.textContent).toContain('Nabil Mejri');
  });

  it('asks a manager to plan a failed delivery again', () => {
    service.findByOrder.and.returnValue(of({
      ...delivery, failureReason: 'CUSTOMER_ABSENT', failedAt: '2026-12-19T10:00:00Z', failureNote: 'Magasin fermé'
    } as Delivery));
    const fixture = create();

    expect(fixture.nativeElement.querySelector('.failure').textContent).toContain('Client absent');
    expect(button(fixture)?.textContent).toContain('Replanifier');
  });

  it('lets a manager report that a shipped order came back, even without a courier', () => {
    const fixture = create('SHIPPED');
    const changed = jasmine.createSpy('changed');
    fixture.componentInstance.changed.subscribe(changed);
    dialog.open.and.returnValue({ afterClosed: () => of(true) });

    fixture.nativeElement.querySelector('#fail-button').click();
    dialog.open.calls.mostRecent().args[1].data.send('REFUSED', null);

    expect(service.failByManager).toHaveBeenCalledWith(7, 'REFUSED', null);
    expect(changed).toHaveBeenCalled();
    TestBed.resetTestingModule();
    expect(create('SHIPPED', false).nativeElement.querySelector('#fail-button')).toBeNull();
  });

  it('does not offer to choose a courier when the delivery could not be read', () => {
    service.findByOrder.and.returnValue(throwError(() => new Error('down')));
    const fixture = create();

    expect(button(fixture)).toBeNull();
    expect(fixture.nativeElement.querySelector('.delivery-error')).not.toBeNull();
  });
});
