import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ActivatedRoute, convertToParamMap } from '@angular/router';
import { RouterTestingModule } from '@angular/router/testing';
import { of } from 'rxjs';

import { PurchaseOrder } from '../../../core/models/purchase.models';
import { PurchaseOrderService } from '../../../core/services/purchase-order.service';
import { SharedModule } from '../../../shared/shared.module';
import { testPurchaseOrder } from '../purchase-test-data';
import { PurchaseDetailComponent } from './purchase-detail.component';

describe('PurchaseDetailComponent', () => {
  let purchases: jasmine.SpyObj<PurchaseOrderService>;
  let dialog: { open: jasmine.Spy };
  let snackBar: { open: jasmine.Spy };

  function create(order: PurchaseOrder): ComponentFixture<PurchaseDetailComponent> {
    purchases.get.and.returnValue(of(order));
    TestBed.configureTestingModule({
      declarations: [PurchaseDetailComponent],
      imports: [SharedModule, NoopAnimationsModule, RouterTestingModule],
      providers: [
        { provide: PurchaseOrderService, useValue: purchases },
        { provide: MatDialog, useValue: dialog },
        { provide: MatSnackBar, useValue: snackBar },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({ id: '9' }) } } }
      ]
    });
    const fixture = TestBed.createComponent(PurchaseDetailComponent);
    fixture.detectChanges();
    return fixture;
  }

  const button = (fixture: ComponentFixture<PurchaseDetailComponent>, id: string) =>
    fixture.nativeElement.querySelector(`#${id}`) as HTMLButtonElement | null;

  beforeEach(() => {
    purchases = jasmine.createSpyObj<PurchaseOrderService>('PurchaseOrderService', ['get', 'changeStatus', 'downloadPdf']);
    dialog = { open: jasmine.createSpy('open') };
    snackBar = { open: jasmine.createSpy('open') };
  });

  it('offers to edit and send a draft, but not to receive it', () => {
    purchases.changeStatus.and.returnValue(of(testPurchaseOrder({ status: 'SENT' })));
    const fixture = create(testPurchaseOrder({ status: 'DRAFT' }));
    expect(button(fixture, 'edit-button')).not.toBeNull();
    expect(button(fixture, 'receive-button')).toBeNull();

    button(fixture, 'send-button')?.click();
    fixture.detectChanges();

    expect(purchases.changeStatus).toHaveBeenCalledWith(9, 'SENT');
    expect(button(fixture, 'receive-button')).not.toBeNull();
    expect(button(fixture, 'edit-button')).toBeNull();
  });

  it('receives through the dialog and shows what came', () => {
    const received = testPurchaseOrder({
      status: 'RECEIVED',
      items: testPurchaseOrder().items.map(item => ({ ...item, receivedQuantity: item.quantity })),
      receptions: [{ receivedAt: '2026-12-22T10:00:00Z', productReference: 'REF-1', productName: 'Produit 1', quantity: 6,
        receivedBy: 'manager@techdistrib.tn', note: 'BL 554' }]
    });
    dialog.open.and.returnValue({ afterClosed: () => of(received) });
    const fixture = create(testPurchaseOrder({ status: 'PARTIALLY_RECEIVED' }));

    button(fixture, 'receive-button')?.click();
    fixture.detectChanges();

    expect(dialog.open.calls.mostRecent().args[1].data.id).toBe(9);
    expect(fixture.nativeElement.textContent).toContain('BL 554');
    expect(fixture.nativeElement.querySelector('.status-chip').textContent).toContain('Reçu');
    expect(snackBar.open).toHaveBeenCalledWith('Tout est reçu : le stock est à jour.', 'OK', jasmine.any(Object));
    expect(button(fixture, 'receive-button')).toBeNull();
  });

  it('closes an order partly received once confirmed', () => {
    dialog.open.and.returnValue({ afterClosed: () => of(true) });
    purchases.changeStatus.and.returnValue(of(testPurchaseOrder({ status: 'CLOSED' })));
    const fixture = create(testPurchaseOrder({ status: 'PARTIALLY_RECEIVED' }));
    expect(button(fixture, 'cancel-button')).toBeNull();

    button(fixture, 'close-button')?.click();
    fixture.detectChanges();

    expect(purchases.changeStatus).toHaveBeenCalledWith(9, 'CLOSED');
    expect(fixture.nativeElement.querySelector('.status-chip').textContent).toContain('Soldé');
  });
});
