import { DOCUMENT } from '@angular/common';
import { Component, ElementRef, ViewChild, inject } from '@angular/core';
import { MAT_DIALOG_DATA } from '@angular/material/dialog';

import { OrderItem } from '../../../core/models/order.models';
import { PAYMENT_METHOD_LABELS } from '../../../core/models/payment.models';
import { Sale, SaleSettings, withTax } from '../../../core/models/sale.models';
import { InvoiceService } from '../../../core/services/invoice.service';
import { extractErrorMessage } from '../../../core/utils/http-error.util';
import { printReceipt } from './print-receipt';

export interface ReceiptData {
  sale: Sale;
  settings: SaleSettings;
  /** The sale has just been made: the change to give back is shown in large. */
  justSold: boolean;
}

/** The receipt of a sale, to print on a till printer (80 mm) or any other. */
@Component({
  selector: 'app-receipt-dialog',
  templateUrl: './receipt-dialog.component.html',
  styleUrls: ['./receipt-dialog.component.scss']
})
export class ReceiptDialogComponent {
  private readonly invoices = inject(InvoiceService);
  private readonly document = inject(DOCUMENT);
  readonly data = inject<ReceiptData>(MAT_DIALOG_DATA);
  readonly sale = this.data.sale;
  readonly settings = this.data.settings;

  @ViewChild('receipt', { static: true }) private readonly receipt!: ElementRef<HTMLElement>;

  downloading = false;
  errorMessage: string | null = null;

  get methodLabel(): string {
    return this.sale.method ? PAYMENT_METHOD_LABELS[this.sale.method] : '';
  }

  lineTotal(item: OrderItem): number {
    return withTax(item.subtotal, this.sale.taxRate);
  }

  unitPrice(item: OrderItem): number {
    return withTax(item.unitPrice, this.sale.taxRate);
  }

  print(): void {
    printReceipt(this.receipt.nativeElement, this.document);
  }

  downloadInvoice(): void {
    this.downloading = true;
    this.errorMessage = null;
    this.invoices.downloadPdf(this.sale.invoiceId).subscribe({
      next: pdf => {
        this.downloading = false;
        const url = URL.createObjectURL(pdf);
        const link = this.document.createElement('a');
        link.href = url;
        link.download = `facture-${this.sale.invoiceNumber}.pdf`;
        link.click();
        setTimeout(() => URL.revokeObjectURL(url));
      },
      error: (error: unknown) => {
        this.downloading = false;
        this.errorMessage = extractErrorMessage(error, 'La facture n\'a pas pu être téléchargée. Réessayez.');
      }
    });
  }
}
