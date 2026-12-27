import { registerLocaleData } from '@angular/common';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';

import { SharedModule } from '../../../shared/shared.module';
import { LineEditorData, LineEditorDialogComponent } from './line-editor-dialog.component';

registerLocaleData(localeFr);

describe('LineEditorDialogComponent', () => {
  let dialogRef: jasmine.SpyObj<MatDialogRef<LineEditorDialogComponent>>;
  let fixture: ComponentFixture<LineEditorDialogComponent>;

  function create(changes: Partial<LineEditorData> = {}): void {
    dialogRef = jasmine.createSpyObj<MatDialogRef<LineEditorDialogComponent>>('MatDialogRef', ['close']);
    TestBed.configureTestingModule({
      declarations: [LineEditorDialogComponent],
      imports: [SharedModule, NoopAnimationsModule],
      providers: [
        {
          provide: MAT_DIALOG_DATA,
          useValue: { title: 'Huile', price: 11.9, quantity: 2, maxQuantity: 3, discountRate: 0, maxDiscount: 10, ...changes }
        },
        { provide: MatDialogRef, useValue: dialogRef },
        { provide: LOCALE_ID, useValue: 'fr' }
      ]
    });
    fixture = TestBed.createComponent(LineEditorDialogComponent);
    fixture.detectChanges();
  }

  const query = (selector: string) => fixture.nativeElement.querySelector(selector) as HTMLButtonElement | null;
  function click(selector: string): void {
    query(selector)?.click();
    fixture.detectChanges();
  }
  const submit = () => click('button[type="submit"]');

  it('changes the quantity within the stock and picks a usual discount', () => {
    create();
    click('.more');
    expect(query('.more')?.disabled).toBeTrue();

    const rates = Array.from(fixture.nativeElement.querySelectorAll('.rate'), (b: Element) => b.textContent?.trim());
    expect(rates).toEqual(['Aucune', '5 %', '10 %']);
    click('.rate:nth-child(3)');
    expect(query('.preview')?.textContent).toContain('10,710 TND');
    submit();

    expect(dialogRef.close).toHaveBeenCalledWith({ quantity: 3, discountRate: 10 });
  });

  it('refuses a discount above the limit', () => {
    create();
    fixture.componentInstance.discount.setValue(15);
    submit();

    expect(dialogRef.close).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('De 0 à 10 %');
  });

  it('removes the line', () => {
    create();
    click('.remove');

    expect(dialogRef.close).toHaveBeenCalledWith('remove');
  });

  it('only changes the discount of the whole ticket', () => {
    create({ title: 'Remise sur le ticket', quantity: null, maxDiscount: 100 });
    expect(query('.stepper')).toBeNull();
    expect(query('.remove')).toBeNull();

    click('.rate:nth-child(5)');
    submit();
    expect(dialogRef.close).toHaveBeenCalledWith({ quantity: null, discountRate: 20 });
  });
});
