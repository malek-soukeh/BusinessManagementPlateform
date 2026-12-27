import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of } from 'rxjs';

import { Delivery } from '../../../core/models/delivery.models';
import { DeliveryService } from '../../../core/services/delivery.service';
import { SharedModule } from '../../../shared/shared.module';
import { RefusalDialogComponent } from './refusal-dialog.component';

describe('RefusalDialogComponent', () => {
  const delivery = {
    id: 9, orderNumber: 'ORD-2026-00007', customerName: 'Sami Trabelsi',
    items: [
      { orderItemId: 1, productReference: 'K1', productName: 'Clavier', quantity: 2 },
      { orderItemId: 2, productReference: 'S1', productName: 'Souris', quantity: 1 }
    ]
  } as Delivery;
  let service: jasmine.SpyObj<DeliveryService>;
  let dialogRef: { close: jasmine.Spy };
  let fixture: ComponentFixture<RefusalDialogComponent>;

  beforeEach(() => {
    service = jasmine.createSpyObj<DeliveryService>('DeliveryService', ['refuse']);
    service.refuse.and.returnValue(of(delivery));
    dialogRef = { close: jasmine.createSpy('close') };
    TestBed.configureTestingModule({
      declarations: [RefusalDialogComponent],
      imports: [SharedModule, NoopAnimationsModule],
      providers: [
        { provide: DeliveryService, useValue: service },
        { provide: MatDialogRef, useValue: dialogRef },
        { provide: MAT_DIALOG_DATA, useValue: delivery }
      ]
    });
    fixture = TestBed.createComponent(RefusalDialogComponent);
    fixture.detectChanges();
  });

  const text = () => (fixture.nativeElement.textContent as string).replace(/\s+/g, ' ');
  function submit(): void {
    (fixture.nativeElement.querySelector('button[type=submit]') as HTMLButtonElement).click();
    fixture.detectChanges();
  }

  it('needs a reason and at least one unit refused', () => {
    submit();
    expect(service.refuse).not.toHaveBeenCalled();

    fixture.componentInstance.form.controls.reason.setValue('Abîmé');
    submit();
    expect(text()).toContain('Indiquez au moins un article refusé.');
  });

  it('refuses neither everything nor more than delivered', () => {
    const [keyboards, mice] = fixture.componentInstance.lines;
    fixture.componentInstance.form.controls.reason.setValue('Abîmé');
    keyboards.refused.setValue(3);
    submit();
    expect(service.refuse).not.toHaveBeenCalled();

    keyboards.refused.setValue(2);
    mice.refused.setValue(1);
    submit();
    expect(text()).toContain('Tout est refusé');
    expect(service.refuse).not.toHaveBeenCalled();
  });

  it('records the units refused', () => {
    fixture.componentInstance.form.controls.reason.setValue(' Carton abîmé ');
    fixture.componentInstance.lines[0].refused.setValue(1);

    submit();

    expect(service.refuse).toHaveBeenCalledOnceWith(9, { reason: 'Carton abîmé', items: [{ orderItemId: 1, quantity: 1 }] });
    expect(dialogRef.close).toHaveBeenCalledWith(delivery);
  });
});
