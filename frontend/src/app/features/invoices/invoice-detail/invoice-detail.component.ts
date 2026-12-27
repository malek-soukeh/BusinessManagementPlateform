import { DOCUMENT, formatNumber } from '@angular/common';
import { VatLine, vatLines } from '../../../core/models/vat.models';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, LOCALE_ID, OnInit, inject } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute } from '@angular/router';
import { catchError, filter, of, switchMap, tap } from 'rxjs';

import {
  CreditNote, INVOICE_STATUS_LABELS, INVOICE_STATUS_TONES, Invoice, InvoiceStatus, PAYMENT_STATUS_LABELS, PAYMENT_STATUS_TONES,
  PaymentStatus, canCancelInvoice
} from '../../../core/models/invoice.models';
import {
  PAYMENT_METHOD_ICONS, PAYMENT_METHOD_LABELS, Payment, PaymentMethod
} from '../../../core/models/payment.models';
import { AuthService } from '../../../core/services/auth.service';
import { InvoiceService } from '../../../core/services/invoice.service';
import { PaymentService } from '../../../core/services/payment.service';
import { extractErrorMessage } from '../../../core/utils/http-error.util';
import {
  ConfirmDialogComponent, ConfirmDialogData
} from '../../../shared/components/confirm-dialog/confirm-dialog.component';
import { CancelPaymentDialogComponent } from '../cancel-payment-dialog/cancel-payment-dialog.component';
import {
  ReturnDialogComponent, ReturnDialogData
} from '../../../shared/components/return-dialog/return-dialog.component';
import { PaymentDialogComponent, PaymentDialogData } from '../payment-dialog/payment-dialog.component';

@Component({
  selector: 'app-invoice-detail',
  templateUrl: './invoice-detail.component.html',
  styleUrls: ['./invoice-detail.component.scss']
})
export class InvoiceDetailComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly invoices = inject(InvoiceService);
  private readonly paymentService = inject(PaymentService);
  private readonly auth = inject(AuthService);
  private readonly dialog = inject(MatDialog);
  private readonly snackBar = inject(MatSnackBar);
  private readonly document = inject(DOCUMENT);
  private readonly locale = inject(LOCALE_ID);

  /** Only administrators and managers cancel an invoice (the API refuses the others). */
  readonly canManage = this.auth.hasAnyRole(['ADMIN', 'MANAGER']);
  readonly columns = ['product', 'quantity', 'unitPrice', 'subtotal'];

  private returnAsked = this.route.snapshot.queryParamMap.has('retour');
  invoiceId: number | null = null;
  invoice: Invoice | null = null;
  loading = true;
  loadError: string | null = null;
  busy = false;
  downloading = false;
  actionError: string | null = null;

  payments: Payment[] = [];
  paymentsLoading = true;
  paymentsError: string | null = null;

  get canCancel(): boolean {
    return this.canManage && this.invoice !== null && canCancelInvoice(this.invoice);
  }

  /** The API takes payments on an issued invoice, from an administrator or a manager. */
  get canPay(): boolean {
    return this.canManage && this.remaining > 0
      && this.invoice?.status === 'ISSUED';
  }

   /** Paid and remaining amounts are computed by the API (never negative, 0 on a cancelled invoice). */
  get paid(): number {
    return this.invoice?.paidAmount ?? 0;
  }

  get remaining(): number {
    return this.invoice?.remainingAmount ?? 0;
  }

  /** Share of the invoice already paid, in percent. */
  get paidRate(): number {
    const total = (this.invoice?.totalAmount ?? 0) - (this.invoice?.creditedAmount ?? 0);
    return total > 0 ? Math.min((this.paid * 100) / total, 100) : 100;
  }

  /** A return is possible once the goods were delivered, while something is left to return. */
  get canReturn(): boolean {
    const invoice = this.invoice;
    return this.canManage && invoice !== null && invoice.status !== 'CANCELLED' && invoice.orderStatus === 'DELIVERED'
      && invoice.items.some(item => item.quantity > (item.returnedQuantity ?? 0));
  }

  /** A credit note that gave money back locks the payments. */
  canCancelPayment(payment: Payment): boolean {
    return this.canManage && !payment.refundedAt && !this.invoice?.refundedAmount && this.invoice?.status !== 'CANCELLED';
  }

  /** VAT rate the invoice was issued with (kept by the API on each invoice). */
  get taxes(): VatLine[] {
    return this.invoice ? vatLines(this.invoice) : [];
  }

  ngOnInit(): void {
    const id = Number(this.route.snapshot.paramMap.get('id'));
    if (!Number.isInteger(id) || id <= 0) {
      this.loading = false;
      this.loadError = 'Facture introuvable.';
      return;
    }
    this.invoiceId = id;
    this.load();
    this.loadPayments();
  }

  load(): void {
    if (this.invoiceId === null) {
      return;
    }
    this.loading = true;
    this.loadError = null;
    this.invoices.get(this.invoiceId).subscribe({
      next: invoice => {
        this.invoice = invoice;
        this.loading = false;
        if (this.returnAsked) {
          // Opened from the order with "Retour client".
          this.returnAsked = false;
          if (this.canReturn) {
            this.recordReturn();
          }
        }
      },
      error: (error: unknown) => {
        this.loading = false;
        // The API answers 404 as well when an employee opens the invoice of an order he did not create.
        this.loadError = error instanceof HttpErrorResponse && error.status === 404
          ? 'Facture introuvable.'
          : extractErrorMessage(error, 'Impossible de charger la facture.');
      }
    });
  }

  loadPayments(): void {
    if (this.invoiceId === null) {
      return;
    }
    this.paymentsLoading = true;
    this.paymentsError = null;
    this.paymentService.list(this.invoiceId).pipe(
      catchError((error: unknown) => {
        this.paymentsError = extractErrorMessage(error, 'Impossible de charger les paiements.');
        return of<Payment[]>([]);
      })
    ).subscribe(payments => {
      this.payments = payments;
      this.paymentsLoading = false;
    });
  }

  methodLabel(method: PaymentMethod): string {
    return PAYMENT_METHOD_LABELS[method];
  }

  methodIcon(method: PaymentMethod): string {
    return PAYMENT_METHOD_ICONS[method];
  }

  recordPayment(): void {
    const invoice = this.invoice;
    if (!invoice) {
      return;
    }
    this.dialog
      .open<PaymentDialogComponent, PaymentDialogData, Payment>(PaymentDialogComponent, {
        data: { invoice, remaining: this.remaining }, width: '480px', maxWidth: '95vw'
      })
      .afterClosed()
      .pipe(filter((payment): payment is Payment => !!payment))
      .subscribe(payment => {
        const amount = formatNumber(payment.amount, this.locale, '1.3-3');
        this.snackBar.open(`Paiement de ${amount} TND enregistré.`, 'OK', { duration: 4000 });
        // The status of the invoice changes once it is fully paid: both are read again.
        this.load();
        this.loadPayments();
      });
  }

  cancelPayment(payment: Payment): void {
    this.dialog
      .open<CancelPaymentDialogComponent, Payment, Payment>(CancelPaymentDialogComponent, {
        data: payment, width: '480px', maxWidth: '95vw'
      })
      .afterClosed()
      .pipe(filter((cancelled): cancelled is Payment => !!cancelled))
      .subscribe(() => {
        this.snackBar.open('Paiement annulé : la facture est de nouveau à payer.', 'OK', { duration: 4000 });
        this.load();
        this.loadPayments();
      });
  }

  recordReturn(): void {
    const invoice = this.invoice;
    if (!invoice) {
      return;
    }
    this.dialog
      .open<ReturnDialogComponent, ReturnDialogData, CreditNote>(ReturnDialogComponent, {
        data: { invoice, send: payload => this.invoices.createCreditNote(invoice.id, payload) },
        width: '560px', maxWidth: '95vw'
      })
      .afterClosed()
      .pipe(filter((note): note is CreditNote => !!note))
      .subscribe(note => {
        const amount = formatNumber(note.totalAmount, this.locale, '1.3-3');
        this.snackBar.open(`Avoir ${note.creditNoteNumber} de ${amount} TND créé.`, 'OK', { duration: 5000 });
        this.load();
      });
  }

  statusLabel(status: InvoiceStatus): string {
    return INVOICE_STATUS_LABELS[status];
  }

  statusTone(status: InvoiceStatus): string {
    return `tone-${INVOICE_STATUS_TONES[status]}`;
  }

  paymentLabel(status: PaymentStatus): string {
    return PAYMENT_STATUS_LABELS[status];
  }

  paymentTone(status: PaymentStatus): string {
    return `tone-${PAYMENT_STATUS_TONES[status]}`;
  }

  print(): void {
    this.document.defaultView?.print();
  }

  /** Downloads the PDF made by the API: the call carries the token, so a plain link would not do. */
  downloadPdf(): void {
    const invoice = this.invoice;
    if (!invoice || this.downloading) {
      return;
    }
    this.downloading = true;
    this.invoices.downloadPdf(invoice.id).subscribe({
      next: pdf => {
        this.downloading = false;
        const url = URL.createObjectURL(pdf);
        const link = this.document.createElement('a');
        link.href = url;
        link.download = `facture-${invoice.invoiceNumber}.pdf`;
        link.click();
        // The browser has started the download: the object URL can go.
        setTimeout(() => URL.revokeObjectURL(url));
      },
      error: () => {
        this.downloading = false;
        this.snackBar.open('Le PDF de la facture n\'a pas pu être téléchargé. Réessayez.', 'OK', { duration: 5000 });
      }
    });
  }

  cancel(): void {
    const invoice = this.invoice;
    if (!invoice) {
      return;
    }
    const data: ConfirmDialogData = {
      title: 'Annuler la facture',
      message: `La facture ${invoice.invoiceNumber} sera annulée et ne pourra plus recevoir de paiement. `
        + `La commande ${invoice.orderNumber} pourra être facturée à nouveau. Cette action est définitive.`,
      confirmLabel: 'Annuler la facture',
      destructive: true
    };

    this.dialog
      .open<ConfirmDialogComponent, ConfirmDialogData, boolean>(ConfirmDialogComponent, { data })
      .afterClosed()
      .pipe(
        filter(confirmed => confirmed === true),
        tap(() => {
          this.busy = true;
          this.actionError = null;
        }),
        switchMap(() => this.invoices.cancel(invoice.id))
      )
      .subscribe({
        next: updated => {
          this.busy = false;
          this.invoice = updated;
          this.snackBar.open(`Facture ${updated.invoiceNumber} annulée.`, 'OK', { duration: 4000 });
        },
        error: (error: unknown) => {
          this.busy = false;
          this.actionError = extractErrorMessage(error, 'Annulation impossible.');
        }
      });
  }
}
