import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { RouterTestingModule } from '@angular/router/testing';
import { of } from 'rxjs';

import { PurchaseOrderService } from '../../../core/services/purchase-order.service';
import { SharedModule } from '../../../shared/shared.module';
import { PurchaseListComponent } from './purchase-list.component';

describe('PurchaseListComponent', () => {
  let purchases: jasmine.SpyObj<PurchaseOrderService>;

  function create(): ComponentFixture<PurchaseListComponent> {
    TestBed.configureTestingModule({
      declarations: [PurchaseListComponent],
      imports: [SharedModule, NoopAnimationsModule, RouterTestingModule],
      providers: [{ provide: PurchaseOrderService, useValue: purchases }]
    });
    const fixture = TestBed.createComponent(PurchaseListComponent);
    fixture.detectChanges();
    return fixture;
  }

  beforeEach(() => {
    purchases = jasmine.createSpyObj<PurchaseOrderService>('PurchaseOrderService', ['list']);
  });

  it('lists the purchase orders with their supplier, total and status', () => {
    purchases.list.and.returnValue(of({ content: [{
      id: 9, orderNumber: 'BC-2026-00009', supplierId: 4, supplierName: 'Sotudis', orderDate: '2026-12-20',
      expectedDate: null, status: 'PARTIALLY_RECEIVED', totalAmount: 105, itemCount: 2
    }], page: 0, size: 10, totalElements: 1, totalPages: 1 }));
    const fixture = create();
    const text = fixture.nativeElement.textContent as string;

    expect(text).toContain('BC-2026-00009');
    expect(text).toContain('Sotudis');
    expect(text).toContain('Reçu en partie');
    expect(text).toContain('105.000');
  });

  it('filters by status from the empty list', () => {
    purchases.list.and.returnValue(of({ content: [], page: 0, size: 10, totalElements: 0, totalPages: 0 }));
    const fixture = create();
    expect(fixture.nativeElement.textContent).toContain('Aucun bon de commande');

    fixture.componentInstance.onStatusChange('SENT');

    expect(purchases.list).toHaveBeenCalledWith({ q: '', status: 'SENT', page: 0, size: 10 });
  });
});
