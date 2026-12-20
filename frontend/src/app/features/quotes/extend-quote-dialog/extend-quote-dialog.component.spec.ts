import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of, throwError } from 'rxjs';

import { Quote } from '../../../core/models/quote.models';
import { QuoteService } from '../../../core/services/quote.service';
import { SharedModule } from '../../../shared/shared.module';
import { ExtendQuoteDialogComponent } from './extend-quote-dialog.component';

describe('ExtendQuoteDialogComponent', () => {
  const quote = { id: 7, quoteNumber: 'DEV-2026-00007' } as Quote;
  let service: jasmine.SpyObj<QuoteService>;
  let dialogRef: { close: jasmine.Spy };
  let fixture: ComponentFixture<ExtendQuoteDialogComponent>;

  beforeEach(() => {
    service = jasmine.createSpyObj<QuoteService>('QuoteService', ['extend']);
    service.extend.and.returnValue(of(quote));
    dialogRef = { close: jasmine.createSpy('close') };
    TestBed.configureTestingModule({
      declarations: [ExtendQuoteDialogComponent],
      imports: [SharedModule, NoopAnimationsModule],
      providers: [
        { provide: QuoteService, useValue: service },
        { provide: MatDialogRef, useValue: dialogRef },
        { provide: MAT_DIALOG_DATA, useValue: quote }
      ]
    });
    fixture = TestBed.createComponent(ExtendQuoteDialogComponent);
    fixture.detectChanges();
  });

  function submit(): void {
    (fixture.nativeElement.querySelector('button[type=submit]') as HTMLButtonElement).click();
    fixture.detectChanges();
  }

  it('proposes a month, and refuses a past date', () => {
    expect(fixture.componentInstance.validUntil.value > fixture.componentInstance.today).toBeTrue();
    fixture.componentInstance.validUntil.setValue('2020-01-01');
    submit();
    expect(service.extend).not.toHaveBeenCalled();

    fixture.componentInstance.validUntil.setValue('2099-01-31');
    submit();
    expect(service.extend).toHaveBeenCalledOnceWith(7, '2099-01-31');
    expect(dialogRef.close).toHaveBeenCalledWith(quote);
  });

  it('stays open on an error', () => {
    service.extend.and.returnValue(throwError(() => new Error('down')));
    submit();

    expect(fixture.nativeElement.textContent).toContain('n\'a pas pu être prolongé');
    expect(dialogRef.close).not.toHaveBeenCalled();
  });
});
