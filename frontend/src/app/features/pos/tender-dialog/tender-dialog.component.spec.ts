import { registerLocaleData } from '@angular/common';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';

import { SharedModule } from '../../../shared/shared.module';
import { TenderDialogComponent } from './tender-dialog.component';

registerLocaleData(localeFr);

describe('TenderDialogComponent', () => {
  let dialogRef: jasmine.SpyObj<MatDialogRef<TenderDialogComponent>>;
  let fixture: ComponentFixture<TenderDialogComponent>;

  beforeEach(() => {
    dialogRef = jasmine.createSpyObj<MatDialogRef<TenderDialogComponent>>('MatDialogRef', ['close']);
    TestBed.configureTestingModule({
      declarations: [TenderDialogComponent],
      imports: [SharedModule, NoopAnimationsModule],
      providers: [
        { provide: MAT_DIALOG_DATA, useValue: { total: 24.8 } },
        { provide: MatDialogRef, useValue: dialogRef },
        { provide: LOCALE_ID, useValue: 'fr' }
      ]
    });
    fixture = TestBed.createComponent(TenderDialogComponent);
    fixture.detectChanges();
  });

  const query = (selector: string) => fixture.nativeElement.querySelector(selector) as HTMLButtonElement | null;
  const text = () => (fixture.nativeElement.textContent as string).replace(/\s+/g, ' ');
  function click(selector: string): void {
    query(selector)?.click();
    fixture.detectChanges();
  }
  function type(keys: string): void {
    for (const key of keys) {
      click(`.key[aria-label="${key}"]`);
    }
  }

  it('takes the cash handed over on the keypad, and shows the change', () => {
    type('50');

    expect(query('.screen-value')?.textContent).toContain('50');
    expect(text()).toContain('Monnaie à rendre 25,200 TND');
    click('#confirm-tender');

    expect(dialogRef.close).toHaveBeenCalledWith([{ method: 'CASH', amount: 24.8, cashReceived: 50 }]);
  });

  it('offers the exact amount and the banknotes above it', () => {
    const amounts = Array.from(fixture.nativeElement.querySelectorAll('.quick-amount'), (b: Element) => b.textContent?.trim());
    expect(amounts).toEqual(['24,8', '25', '30', '40']);

    click('.quick-amount:nth-child(3)');
    expect(text()).toContain('Monnaie à rendre 5,200 TND');
  });

  it('splits the payment between a card and cash', () => {
    click('#tender-CARD');
    type('10');
    expect(text()).toContain('Reste ensuite 14,800 TND');
    expect(query('#confirm-tender')?.disabled).toBeTrue();

    click('#add-tender');
    expect(text()).toContain('Reste à payer 14,800 TND');
    // Cash comes next, at the exact amount left.
    click('#confirm-tender');

    expect(dialogRef.close).toHaveBeenCalledWith([
      { method: 'CARD', amount: 10, cashReceived: null }, { method: 'CASH', amount: 14.8, cashReceived: 14.8 }
    ]);
  });

  it('never takes more than the total by card, nor cash twice', () => {
    click('#tender-CARD');
    type('30');
    expect(text()).toContain('Au plus 24,800 TND');
    expect(query('#confirm-tender')?.disabled).toBeTrue();
    expect(query('#add-tender')?.disabled).toBeTrue();

    click('.key[aria-label="Effacer"]');
    click('#tender-CASH');
    type('5');
    click('#add-tender');
    expect(query('#tender-CASH')?.disabled).toBeTrue();
  });

  it('types on a physical keyboard, and validates with Enter', () => {
    for (const key of ['2', '5', 'Enter']) {
      fixture.nativeElement.dispatchEvent(new KeyboardEvent('keydown', { key }));
    }

    expect(dialogRef.close).toHaveBeenCalledWith([{ method: 'CASH', amount: 24.8, cashReceived: 25 }]);
  });
});
