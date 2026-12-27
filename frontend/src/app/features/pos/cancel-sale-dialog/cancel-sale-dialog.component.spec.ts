import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of, throwError } from 'rxjs';

import { Role } from '../../../core/models/auth.models';
import { Sale, SaleApprover } from '../../../core/models/sale.models';
import { AuthService } from '../../../core/services/auth.service';
import { SaleService } from '../../../core/services/sale.service';
import { SharedModule } from '../../../shared/shared.module';
import { CancelSaleDialogComponent } from './cancel-sale-dialog.component';

describe('CancelSaleDialogComponent', () => {
  const sale = { id: 7, invoiceNumber: 'INV-1', totalAmount: 24.8, payments: [{ method: 'CASH', amount: 24.8, cashReceived: null, changeDue: null }] } as Sale;
  const approvers: SaleApprover[] = [{ id: 2, name: 'Sami Ben Ali' }, { id: 3, name: 'Nour Trabelsi' }];
  let service: jasmine.SpyObj<SaleService>;
  let dialogRef: { close: jasmine.Spy };
  let fixture: ComponentFixture<CancelSaleDialogComponent>;

  function create(role: Role): void {
    TestBed.configureTestingModule({
      declarations: [CancelSaleDialogComponent],
      imports: [SharedModule, NoopAnimationsModule],
      providers: [
        { provide: SaleService, useValue: service },
        { provide: AuthService, useValue: { hasAnyRole: (roles: Role[]) => roles.includes(role) } },
        { provide: MatDialogRef, useValue: dialogRef },
        { provide: MAT_DIALOG_DATA, useValue: sale }
      ]
    });
    fixture = TestBed.createComponent(CancelSaleDialogComponent);
    fixture.detectChanges();
  }

  function submit(): void {
    (fixture.nativeElement.querySelector('button[type=submit]') as HTMLButtonElement).click();
    fixture.detectChanges();
  }

  function type(selector: string, value: string): void {
    const input = fixture.nativeElement.querySelector(selector) as HTMLInputElement;
    input.value = value;
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
  }

  function pickApprover(name: string): void {
    (fixture.nativeElement.querySelector('mat-select') as HTMLElement).click();
    fixture.detectChanges();
    const option = Array.from(document.querySelectorAll<HTMLElement>('mat-option'))
      .find(candidate => candidate.textContent?.includes(name));
    option?.click();
    fixture.detectChanges();
  }

  beforeEach(() => {
    service = jasmine.createSpyObj<SaleService>('SaleService', ['cancel', 'approvers']);
    service.approvers.and.returnValue(of(approvers));
    dialogRef = { close: jasmine.createSpy('close') };
  });

  it('lets a manager cancel alone, with a reason', () => {
    create('MANAGER');
    expect(fixture.nativeElement.textContent).toContain('espèces');
    expect(fixture.nativeElement.querySelector('.approval')).toBeNull();
    expect(service.approvers).not.toHaveBeenCalled();
    submit();
    expect(service.cancel).not.toHaveBeenCalled();

    service.cancel.and.returnValue(of(sale));
    type('input[formControlName="reason"]', ' Erreur ');
    submit();

    expect(service.cancel).toHaveBeenCalledOnceWith(7, { reason: 'Erreur', approverId: null, approverPin: null });
    expect(dialogRef.close).toHaveBeenCalledWith(sale);
  });

  it('asks a cashier for a manager and his PIN', () => {
    service.cancel.and.returnValue(of(sale));
    create('CASHIER');
    type('input[formControlName="reason"]', 'Retour du client');
    submit();
    expect(service.cancel).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Choisissez le responsable.');

    pickApprover('Nour Trabelsi');
    type('input[formControlName="approverPin"]', '12');
    submit();
    expect(service.cancel).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('4 à 6 chiffres.');

    type('input[formControlName="approverPin"]', '4821');
    submit();

    expect(service.cancel).toHaveBeenCalledOnceWith(7, { reason: 'Retour du client', approverId: 3, approverPin: '4821' });
    expect(dialogRef.close).toHaveBeenCalledWith(sale);
  });

  it('clears a wrong PIN and says so under the field', () => {
    service.approvers.and.returnValue(of([approvers[0]]));
    service.cancel.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 400, error: { code: 'INVALID_POS_PIN', message: 'Wrong PIN' }
    })));
    create('CASHIER');
    type('input[formControlName="reason"]', 'Erreur');
    type('input[formControlName="approverPin"]', '0000');
    submit();

    expect(service.cancel).toHaveBeenCalledOnceWith(7, { reason: 'Erreur', approverId: 2, approverPin: '0000' });
    expect((fixture.nativeElement.querySelector('input[formControlName="approverPin"]') as HTMLInputElement).value).toBe('');
    expect(fixture.nativeElement.textContent).toContain('Code PIN incorrect.');
    expect(dialogRef.close).not.toHaveBeenCalled();
  });

  it('tells a cashier when no manager has a PIN yet', () => {
    service.approvers.and.returnValue(of([]));
    create('CASHIER');

    expect(fixture.nativeElement.querySelector('.no-approver').textContent).toContain('Mon profil');
    expect((fixture.nativeElement.querySelector('button[type=submit]') as HTMLButtonElement).disabled).toBeTrue();
  });

  it('explains a refusal', () => {
    service.cancel.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 409, error: { code: 'SALE_ALREADY_CANCELLED', message: 'The sale is already cancelled: ORD-1' }
    })));
    create('MANAGER');
    type('input[formControlName="reason"]', 'Erreur');
    submit();

    expect(fixture.nativeElement.querySelector('.form-error').textContent).toContain('déjà annulée');
    expect(dialogRef.close).not.toHaveBeenCalled();
  });
});
