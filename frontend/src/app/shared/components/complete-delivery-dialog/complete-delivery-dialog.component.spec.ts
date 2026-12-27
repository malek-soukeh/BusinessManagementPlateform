import { registerLocaleData } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of, throwError } from 'rxjs';

import { SharedModule } from '../../shared.module';
import { CompleteDeliveryData, CompleteDeliveryDialogComponent } from './complete-delivery-dialog.component';

registerLocaleData(localeFr);

describe('CompleteDeliveryDialogComponent', () => {
  let send: jasmine.Spy;
  let dialogRef: { close: jasmine.Spy };
  let fixture: ComponentFixture<CompleteDeliveryDialogComponent>;

  function create(changes: Partial<CompleteDeliveryData> = {}): void {
    send = jasmine.createSpy('send').and.returnValue(of(null));
    dialogRef = { close: jasmine.createSpy('close') };
    TestBed.configureTestingModule({
      imports: [SharedModule, NoopAnimationsModule],
      providers: [
        { provide: MatDialogRef, useValue: dialogRef },
        { provide: LOCALE_ID, useValue: 'fr' },
        {
          provide: MAT_DIALOG_DATA,
          useValue: {
            orderNumber: 'ORD-2026-00007', customerName: 'Sami Trabelsi', amountDue: 239, collect: true,
            askRecipient: true, send: (...args: unknown[]) => send(...args), ...changes
          }
        }
      ]
    });
    fixture = TestBed.createComponent(CompleteDeliveryDialogComponent);
    fixture.detectChanges();
  }

  const text = () => (fixture.nativeElement.textContent as string).replace(/\s+/g, ' ');

  function type(value: string): void {
    const input: HTMLInputElement = fixture.nativeElement.querySelector('input');
    input.value = value;
    input.dispatchEvent(new Event('input'));
  }

  function submit(): void {
    // A form the component does not handle would reload the page: refused here, so that the test fails instead.
    let reloads = false;
    const guard = (event: Event) => {
      reloads = !event.defaultPrevented;
      event.preventDefault();
    };
    document.addEventListener('submit', guard);
    (fixture.nativeElement.querySelector('button[type=submit]') as HTMLButtonElement).click();
    document.removeEventListener('submit', guard);
    fixture.detectChanges();
    expect(reloads).toBeFalse();
  }

  it('asks who received the goods', () => {
    create();
    submit();

    expect(send).not.toHaveBeenCalled();
    expect(text()).toContain('Indiquez qui a reçu la marchandise.');
  });

  it('collects the amount due in cash by default', () => {
    create();
    expect(text()).toContain('À encaisser 239,000 TND');

    type(' Bilel ');
    submit();

    expect(send).toHaveBeenCalledOnceWith('Bilel', 'CASH');
    expect(dialogRef.close).toHaveBeenCalledWith(true);
  });

  it('always collects the whole amount: no paying later, no part', () => {
    create();

    expect(text()).toContain('Le client paie la totalité à la livraison');
    expect(text()).not.toContain('plus tard');
    expect(fixture.nativeElement.querySelector('mat-slide-toggle')).toBeNull();
    expect(fixture.nativeElement.querySelectorAll('input').length).toBe(1);
  });

  it('asks a manager only how the customer paid', () => {
    create({ askRecipient: false, amountDue: null });
    expect(fixture.nativeElement.querySelector('input[formcontrolname=recipient]')).toBeNull();
    fixture.componentInstance.method.setValue('CHECK');

    submit();

    expect(send).toHaveBeenCalledOnceWith(null, 'CHECK');
  });

  it('asks nothing about money when nothing is to collect', () => {
    create({ collect: false });
    expect(fixture.nativeElement.querySelector('.payment')).toBeNull();
    type('Bilel');

    submit();

    expect(send).toHaveBeenCalledOnceWith('Bilel', null);
  });

  it('keeps what was typed when the network fails', () => {
    create();
    send.and.returnValue(throwError(() => new HttpErrorResponse({ status: 0 })));
    type('Sami');

    submit();

    expect(fixture.nativeElement.querySelector('.form-error').textContent).toContain('Serveur injoignable');
    expect(fixture.componentInstance.recipient.value).toBe('Sami');
    expect(dialogRef.close).not.toHaveBeenCalled();
  });
});
