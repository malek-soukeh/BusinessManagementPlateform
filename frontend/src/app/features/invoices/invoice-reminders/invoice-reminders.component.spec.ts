import { registerLocaleData } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID, SimpleChange } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of, throwError } from 'rxjs';

import { Invoice } from '../../../core/models/invoice.models';
import { Reminder, ReminderHistory } from '../../../core/models/reminder.models';
import { ReminderService } from '../../../core/services/reminder.service';
import { translateApiError } from '../../../core/utils/api-messages';
import { SharedModule } from '../../../shared/shared.module';
import { InvoiceRemindersComponent } from './invoice-reminders.component';

registerLocaleData(localeFr);

describe('InvoiceRemindersComponent', () => {
  const invoice = { id: 4, invoiceNumber: 'INV-2026-00004' } as Invoice;
  const reminder = (changes: Partial<Reminder> = {}): Reminder => ({
    id: 1, level: 1, recipient: 'sami@mail.tn', status: 'SENT', error: null, automatic: true, sentBy: null,
    sentAt: '2026-12-10T08:00:00Z', ...changes
  });
  const history = (changes: Partial<ReminderHistory> = {}): ReminderHistory => ({
    emailEnabled: true, remindable: true, nextLevel: 2, recipient: 'sami@mail.tn', reminders: [reminder()],
    ...changes
  });

  let service: jasmine.SpyObj<ReminderService>;
  let dialog: { open: jasmine.Spy };
  let snackBar: { open: jasmine.Spy };

  function create(canManage = true): ComponentFixture<InvoiceRemindersComponent> {
    TestBed.configureTestingModule({
      declarations: [InvoiceRemindersComponent],
      imports: [SharedModule, NoopAnimationsModule],
      providers: [
        { provide: ReminderService, useValue: service },
        { provide: MatDialog, useValue: dialog },
        { provide: MatSnackBar, useValue: snackBar },
        { provide: LOCALE_ID, useValue: 'fr' }
      ]
    });
    const fixture = TestBed.createComponent(InvoiceRemindersComponent);
    fixture.componentInstance.invoice = invoice;
    fixture.componentInstance.canManage = canManage;
    fixture.componentInstance.ngOnChanges({ invoice: new SimpleChange(null, invoice, true) });
    fixture.detectChanges();
    return fixture;
  }

  const text = (fixture: ComponentFixture<InvoiceRemindersComponent>) =>
    (fixture.nativeElement.textContent as string).replace(/\s+/g, ' ');
  const button = (fixture: ComponentFixture<InvoiceRemindersComponent>) =>
    fixture.nativeElement.querySelector('#remind-button') as HTMLButtonElement | null;

  beforeEach(() => {
    service = jasmine.createSpyObj<ReminderService>('ReminderService', ['history', 'send']);
    service.history.and.returnValue(of(history()));
    dialog = { open: jasmine.createSpy('open').and.returnValue({ afterClosed: () => of(true) }) };
    snackBar = { open: jasmine.createSpy('open') };
  });

  it('shows the reminders already sent', () => {
    const fixture = create();

    expect(service.history).toHaveBeenCalledWith(4);
    expect(text(fixture)).toContain('Niveau 1 · Rappel courtois');
    expect(text(fixture)).toContain('envoi automatique');
    expect(text(fixture)).toContain('sami@mail.tn');
  });

  it('shows why a reminder failed', () => {
    service.history.and.returnValue(of(history({
      reminders: [reminder({ status: 'FAILED', error: 'Connection refused', automatic: false, sentBy: 'manager@x.tn' })]
    })));

    const content = text(create());

    expect(content).toContain('Échec');
    expect(content).toContain('Connection refused');
    expect(content).toContain('par manager@x.tn');
  });

  it('lets a manager send the next level, after confirmation', () => {
    service.send.and.returnValue(of(reminder({ id: 2, level: 2, automatic: false })));
    const fixture = create();

    expect(button(fixture)?.textContent).toContain('Envoyer : Relance');
    button(fixture)!.click();

    expect(service.send).toHaveBeenCalledWith(4);
    expect(snackBar.open).toHaveBeenCalledWith('Relance envoyée à sami@mail.tn.', 'OK', jasmine.any(Object));
    expect(service.history).toHaveBeenCalledTimes(2);
  });

  it('tells when the mail server refused the e-mail', () => {
    service.send.and.returnValue(of(reminder({ status: 'FAILED', error: 'Connection refused' })));
    const fixture = create();

    fixture.componentInstance.send();

    expect(snackBar.open).toHaveBeenCalledWith(jasmine.stringContaining('n\'a pas pu partir'), 'OK', jasmine.any(Object));
  });

  it('shows the error of the API under the block', () => {
    service.send.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 409, error: { code: 'MAIL_NOT_CONFIGURED', message: 'No mail server is configured: the reminder cannot be sent' }
    })));
    const fixture = create();

    fixture.componentInstance.send();
    fixture.detectChanges();

    expect(text(fixture)).toContain('L\'envoi d\'e-mails n\'est pas configuré');
    expect(fixture.componentInstance.sending).toBeFalse();
  });

  it('offers no sending to an employee, for a settled invoice or without mail server', () => {
    expect(button(create(false))).toBeNull();

    TestBed.resetTestingModule();
    service.history.and.returnValue(of(history({ remindable: false })));
    expect(button(create())).toBeNull();

    TestBed.resetTestingModule();
    service.history.and.returnValue(of(history({ emailEnabled: false, reminders: [] })));
    const fixture = create();
    expect(button(fixture)).toBeNull();
    expect(text(fixture)).toContain('n\'est pas configuré sur le serveur');
    expect(text(fixture)).toContain('Aucune relance envoyée.');
  });

  it('translates the errors of the reminders', () => {
    expect(translateApiError('INVOICE_NOT_REMINDABLE', 'Invoice INV-2026-00004 cannot be reminded: it must be ISSUED'))
      .toContain('La facture INV-2026-00004 ne peut pas être relancée');
  });
});
