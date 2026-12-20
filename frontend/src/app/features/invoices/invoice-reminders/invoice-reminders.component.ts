import { Component, Input, OnChanges, SimpleChanges, inject } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { filter, switchMap, tap } from 'rxjs';

import { Invoice } from '../../../core/models/invoice.models';
import { REMINDER_LEVEL_LABELS, ReminderHistory, ReminderLevel } from '../../../core/models/reminder.models';
import { ReminderService } from '../../../core/services/reminder.service';
import { extractErrorMessage } from '../../../core/utils/http-error.util';
import {
  ConfirmDialogComponent, ConfirmDialogData
} from '../../../shared/components/confirm-dialog/confirm-dialog.component';

/** The payment reminders of an invoice: their history, and the next one sent by hand. */
@Component({
  selector: 'app-invoice-reminders',
  templateUrl: './invoice-reminders.component.html',
  styleUrls: ['./invoice-reminders.component.scss']
})
export class InvoiceRemindersComponent implements OnChanges {
  private readonly reminders = inject(ReminderService);
  private readonly dialog = inject(MatDialog);
  private readonly snackBar = inject(MatSnackBar);

  @Input({ required: true }) invoice!: Invoice;
  /** Administrators and managers send a reminder by hand (the API refuses the others). */
  @Input() canManage = false;

  history: ReminderHistory | null = null;
  loading = true;
  error: string | null = null;
  sending = false;
  sendError: string | null = null;

  get canSend(): boolean {
    return this.canManage && this.history !== null && this.history.emailEnabled && this.history.remindable
      && this.history.recipient !== null;
  }

  /** Read again when the invoice changes (a payment may have settled it). */
  ngOnChanges(changes: SimpleChanges): void {
    if (changes['invoice']) {
      this.load();
    }
  }

  load(): void {
    this.loading = true;
    this.error = null;
    this.reminders.history(this.invoice.id).subscribe({
      next: history => {
        this.history = history;
        this.loading = false;
      },
      error: (error: unknown) => {
        this.loading = false;
        this.error = extractErrorMessage(error, 'Impossible de charger les relances.');
      }
    });
  }

  levelLabel(level: ReminderLevel): string {
    return REMINDER_LEVEL_LABELS[level];
  }

  send(): void {
    const history = this.history;
    if (!history) {
      return;
    }
    const data: ConfirmDialogData = {
      title: 'Relancer le client',
      message: `« ${this.levelLabel(history.nextLevel)} » sera envoyé à ${history.recipient}, avec la facture `
        + `${this.invoice.invoiceNumber} en PDF.`,
      confirmLabel: 'Envoyer la relance'
    };
    this.dialog
      .open<ConfirmDialogComponent, ConfirmDialogData, boolean>(ConfirmDialogComponent, { data })
      .afterClosed()
      .pipe(
        filter(confirmed => confirmed === true),
        tap(() => {
          this.sending = true;
          this.sendError = null;
        }),
        switchMap(() => this.reminders.send(this.invoice.id))
      )
      .subscribe({
        next: reminder => {
          this.sending = false;
          this.snackBar.open(reminder.status === 'SENT'
            ? `Relance envoyée à ${reminder.recipient}.`
            : 'L\'e-mail n\'a pas pu partir : le serveur d\'e-mail a refusé l\'envoi. Voir l\'historique.',
          'OK', { duration: 5000 });
          this.load();
        },
        error: (error: unknown) => {
          this.sending = false;
          this.sendError = extractErrorMessage(error, 'La relance n\'a pas pu être envoyée.');
        }
      });
  }
}
