import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of, throwError } from 'rxjs';

import { Customer } from '../../../core/models/customer.models';
import { Delivery } from '../../../core/models/delivery.models';
import { Order } from '../../../core/models/order.models';
import { CustomerService } from '../../../core/services/customer.service';
import { DeliveryService } from '../../../core/services/delivery.service';
import { SharedModule } from '../../../shared/shared.module';
import { AssignDeliveryDialogComponent } from './assign-delivery-dialog.component';

describe('AssignDeliveryDialogComponent', () => {
  const order = { id: 7, orderNumber: 'ORD-2026-00007', customerId: 3, customerName: 'Sami Trabelsi' } as Order;
  const delivery = {
    id: 9, courierId: 6, address: 'Sousse', phone: null, plannedDate: '2026-12-22', note: 'Appeler'
  } as Delivery;
  let service: jasmine.SpyObj<DeliveryService>;
  let customers: jasmine.SpyObj<CustomerService>;
  let dialogRef: { close: jasmine.Spy };

  function create(current: Delivery | null = null): ComponentFixture<AssignDeliveryDialogComponent> {
    TestBed.configureTestingModule({
      declarations: [AssignDeliveryDialogComponent],
      imports: [SharedModule, NoopAnimationsModule],
      providers: [
        { provide: DeliveryService, useValue: service },
        { provide: CustomerService, useValue: customers },
        { provide: MatDialogRef, useValue: dialogRef },
        { provide: MAT_DIALOG_DATA, useValue: { order, delivery: current } }
      ]
    });
    const fixture = TestBed.createComponent(AssignDeliveryDialogComponent);
    fixture.detectChanges();
    return fixture;
  }

  beforeEach(() => {
    service = jasmine.createSpyObj<DeliveryService>('DeliveryService', ['couriers', 'assign']);
    service.couriers.and.returnValue(of([{ id: 6, name: 'Nabil Mejri', phone: null }]));
    service.assign.and.returnValue(of(delivery));
    customers = jasmine.createSpyObj<CustomerService>('CustomerService', ['get']);
    customers.get.and.returnValue(of({ address: '12 rue de Marseille', phone: '98765432' } as Customer));
    dialogRef = { close: jasmine.createSpy('close') };
  });

  it('starts from the address of the customer and needs a courier', () => {
    const component = create().componentInstance;

    expect(customers.get).toHaveBeenCalledWith(3);
    expect(component.form.getRawValue()).toEqual({
      courierId: null, address: '12 rue de Marseille', phone: '98765432', plannedDate: '', note: ''
    });
    component.submit();
    expect(service.assign).not.toHaveBeenCalled();

    component.form.controls.courierId.setValue(6);
    component.submit();
    expect(service.assign).toHaveBeenCalledWith(7, {
      courierId: 6, address: '12 rue de Marseille', phone: '98765432', plannedDate: null, note: null
    });
    expect(dialogRef.close).toHaveBeenCalledWith(delivery);
  });

  it('starts from the delivery already planned', () => {
    const component = create(delivery).componentInstance;

    expect(customers.get).not.toHaveBeenCalled();
    expect(component.form.getRawValue()).toEqual({
      courierId: 6, address: 'Sousse', phone: '', plannedDate: '2026-12-22', note: 'Appeler'
    });
  });

  it('asks for another courier when the current one is no longer active', () => {
    expect(create({ ...delivery, courierId: 99 }).componentInstance.form.controls.courierId.value).toBeNull();
  });

  it('explains what to do without any courier', () => {
    service.couriers.and.returnValue(of([]));
    const fixture = create();

    expect(fixture.nativeElement.textContent).toContain('rôle « Livreur »');
    expect(fixture.nativeElement.querySelector('button[type=submit]').disabled).toBeTrue();
  });

  it('shows the refusal of the API in French', () => {
    service.assign.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 409, error: { code: 'INVALID_COURIER', message: 'Not an active courier: 6' }
    })));
    const fixture = create(delivery);

    fixture.componentInstance.submit();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.form-error').textContent).toContain('pas un livreur actif');
    expect(dialogRef.close).not.toHaveBeenCalled();
  });
});
