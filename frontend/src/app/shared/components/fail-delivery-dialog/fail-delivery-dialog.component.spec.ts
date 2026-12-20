import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of, throwError } from 'rxjs';

import { SharedModule } from '../../shared.module';
import { FailDeliveryDialogComponent } from './fail-delivery-dialog.component';

describe('FailDeliveryDialogComponent', () => {
  let send: jasmine.Spy;
  let dialogRef: { close: jasmine.Spy };
  let fixture: ComponentFixture<FailDeliveryDialogComponent>;

  beforeEach(() => {
    send = jasmine.createSpy('send').and.returnValue(of(null));
    dialogRef = { close: jasmine.createSpy('close') };
    TestBed.configureTestingModule({
      imports: [SharedModule, NoopAnimationsModule],
      providers: [
        { provide: MatDialogRef, useValue: dialogRef },
        {
          provide: MAT_DIALOG_DATA,
          useValue: { orderNumber: 'ORD-2026-00007', customerName: 'Sami Trabelsi', hint: 'Rapportez-la.', send }
        }
      ]
    });
    fixture = TestBed.createComponent(FailDeliveryDialogComponent);
    fixture.detectChanges();
  });

  const submit = () => {
    (fixture.nativeElement.querySelector('button[type=submit]') as HTMLButtonElement).click();
    fixture.detectChanges();
  };

  it('needs a reason', () => {
    submit();

    expect(send).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Choisissez une raison.');
  });

  it('sends the reason picked and closes', () => {
    (fixture.nativeElement.querySelector('.reason') as HTMLButtonElement).click();
    submit();

    expect(send).toHaveBeenCalledOnceWith('CUSTOMER_ABSENT', null);
    expect(dialogRef.close).toHaveBeenCalledWith(true);
  });

  it('stays open when the API refuses', () => {
    send.and.returnValue(throwError(() => new Error('down')));
    fixture.componentInstance.form.setValue({ reason: 'OTHER', note: ' Route coupée ' });
    submit();

    expect(send).toHaveBeenCalledWith('OTHER', 'Route coupée');
    expect(dialogRef.close).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('n\'a pas pu être enregistré');
  });
});
