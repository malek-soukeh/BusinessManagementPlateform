import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of, throwError } from 'rxjs';

import { PurchaseOrderService } from '../../../core/services/purchase-order.service';
import { SharedModule } from '../../../shared/shared.module';
import { testPurchaseOrder } from '../purchase-test-data';
import { ReceiveDialogComponent } from './receive-dialog.component';

describe('ReceiveDialogComponent', () => {
  let purchases: jasmine.SpyObj<PurchaseOrderService>;
  let dialogRef: { close: jasmine.Spy };

  function create(): ComponentFixture<ReceiveDialogComponent> {
    const order = testPurchaseOrder({
      items: [
        ...testPurchaseOrder().items,
        { id: 3, productId: 3, productReference: 'REF-3', productName: 'Produit 3', quantity: 2, unitCost: 1, subtotal: 2,
          receivedQuantity: 0 }
      ]
    });
    TestBed.configureTestingModule({
      declarations: [ReceiveDialogComponent],
      imports: [SharedModule, NoopAnimationsModule],
      providers: [
        { provide: PurchaseOrderService, useValue: purchases },
        { provide: MatDialogRef, useValue: dialogRef },
        { provide: MAT_DIALOG_DATA, useValue: order }
      ]
    });
    const fixture = TestBed.createComponent(ReceiveDialogComponent);
    fixture.detectChanges();
    return fixture;
  }

  function quantities(fixture: ComponentFixture<ReceiveDialogComponent>): HTMLInputElement[] {
    return Array.from(fixture.nativeElement.querySelectorAll('input[type="number"]'));
  }

  function confirm(fixture: ComponentFixture<ReceiveDialogComponent>): void {
    (fixture.nativeElement.querySelector('#confirm-reception') as HTMLButtonElement).click();
    fixture.detectChanges();
  }

  beforeEach(() => {
    purchases = jasmine.createSpyObj<PurchaseOrderService>('PurchaseOrderService', ['receive']);
    dialogRef = { close: jasmine.createSpy('close') };
  });

  it('proposes what is left of each open line, and sends only what came', () => {
    const updated = testPurchaseOrder({ status: 'PARTIALLY_RECEIVED' });
    purchases.receive.and.returnValue(of(updated));
    const fixture = create();
    const inputs = quantities(fixture);
    expect(inputs.map(input => input.value)).toEqual(['6', '2']);

    inputs[1].value = '0';
    inputs[1].dispatchEvent(new Event('input'));
    const note = fixture.nativeElement.querySelector('[formControlName="note"]') as HTMLInputElement;
    note.value = ' BL 554 ';
    note.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    confirm(fixture);

    expect(purchases.receive).toHaveBeenCalledWith(9, { items: [{ itemId: 1, quantity: 6 }], note: 'BL 554' });
    expect(dialogRef.close).toHaveBeenCalledWith(updated);
  });

  it('cannot receive nothing or more than is left', () => {
    const fixture = create();

    (fixture.nativeElement.querySelector('#receive-none') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect((fixture.nativeElement.querySelector('#confirm-reception') as HTMLButtonElement).disabled).toBeTrue();

    const input = quantities(fixture)[0];
    input.value = '7';
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    confirm(fixture);

    expect(purchases.receive).not.toHaveBeenCalled();
  });

  it('shows the error of the server and stays open', () => {
    purchases.receive.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 409, error: { code: 'RECEIVED_QUANTITY_TOO_HIGH', message: 'Cannot receive 6 of REF-1: 2 left' }
    })));
    const fixture = create();

    confirm(fixture);

    expect(fixture.nativeElement.textContent).toContain('6 × REF-1 : il n\'en reste que 2 à recevoir.');
    expect(dialogRef.close).not.toHaveBeenCalled();
  });
});
