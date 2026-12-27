import { DOCUMENT } from '@angular/common';
import { Component, OnInit, inject } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute } from '@angular/router';
import { filter, switchMap } from 'rxjs';

import {
  PURCHASE_STATUS_LABELS, PURCHASE_STATUS_TONES, PurchaseOrder, PurchaseOrderStatus
} from '../../../core/models/purchase.models';
import { PurchaseOrderService } from '../../../core/services/purchase-order.service';
import { extractErrorMessage } from '../../../core/utils/http-error.util';
import {
  ConfirmDialogComponent, ConfirmDialogData
} from '../../../shared/components/confirm-dialog/confirm-dialog.component';
import { ReceiveDialogComponent } from '../receive-dialog/receive-dialog.component';

/** A purchase order: its lines, what came, and the next step (send, receive, close). */
@Component({
  selector: 'app-purchase-detail',
  templateUrl: './purchase-detail.component.html',
  styleUrls: ['./purchase-detail.component.scss']
})
export class PurchaseDetailComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly purchases = inject(PurchaseOrderService);
  private readonly dialog = inject(MatDialog);
  private readonly snackBar = inject(MatSnackBar);
  private readonly document = inject(DOCUMENT);

  readonly labels = PURCHASE_STATUS_LABELS;
  readonly tones = PURCHASE_STATUS_TONES;
  readonly columns = ['product', 'ordered', 'received', 'cost', 'subtotal'];

  order: PurchaseOrder | null = null;
  loading = true;
  loadError: string | null = null;
  busy = false;
  downloading = false;

  get canReceive(): boolean {
    return this.order?.status === 'SENT' || this.order?.status === 'PARTIALLY_RECEIVED';
  }

  get canCancel(): boolean {
    return this.order?.status === 'DRAFT' || this.order?.status === 'SENT';
  }

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading = true;
    this.loadError = null;
    this.purchases.get(Number(this.route.snapshot.paramMap.get('id'))).subscribe({
      next: order => {
        this.loading = false;
        this.order = order;
      },
      error: (error: unknown) => {
        this.loading = false;
        this.loadError = extractErrorMessage(error, 'Bon de commande introuvable.');
      }
    });
  }

  send(): void {
    this.change('SENT', 'Bon de commande marqué comme envoyé.');
  }

  cancel(): void {
    this.confirm({
      title: 'Annuler le bon de commande',
      message: 'Le fournisseur ne livrera rien de ce bon. Il reste dans la liste, annulé.',
      confirmLabel: 'Annuler le bon', destructive: true
    }, () => this.change('CANCELLED', 'Bon de commande annulé.'));
  }

  close(): void {
    this.confirm({
      title: 'Solder le bon de commande',
      message: 'Le reste ne sera pas livré : le bon est clos avec ce qui est arrivé.',
      confirmLabel: 'Solder'
    }, () => this.change('CLOSED', 'Bon de commande soldé.'));
  }

  receive(): void {
    const order = this.order;
    if (!order) {
      return;
    }
    this.dialog.open<ReceiveDialogComponent, PurchaseOrder, PurchaseOrder>(ReceiveDialogComponent, {
      data: order, width: '640px', maxWidth: '96vw'
    }).afterClosed().pipe(filter((updated): updated is PurchaseOrder => !!updated)).subscribe(updated => {
      this.order = updated;
      this.snackBar.open(updated.status === 'RECEIVED' ? 'Tout est reçu : le stock est à jour.' : 'Réception enregistrée : le stock est à jour.',
        'OK', { duration: 4000 });
    });
  }

  downloadPdf(): void {
    const order = this.order;
    if (!order || this.downloading) {
      return;
    }
    this.downloading = true;
    this.purchases.downloadPdf(order.id).subscribe({
      next: pdf => {
        this.downloading = false;
        const url = URL.createObjectURL(pdf);
        const link = this.document.createElement('a');
        link.href = url;
        link.download = `bon-de-commande-${order.orderNumber}.pdf`;
        link.click();
        setTimeout(() => URL.revokeObjectURL(url));
      },
      error: () => {
        this.downloading = false;
        this.snackBar.open('Le PDF n\'a pas pu être téléchargé. Réessayez.', 'OK', { duration: 5000 });
      }
    });
  }

  private confirm(data: ConfirmDialogData, then: () => void): void {
    this.dialog.open<ConfirmDialogComponent, ConfirmDialogData, boolean>(ConfirmDialogComponent, { data })
      .afterClosed().pipe(filter(confirmed => confirmed === true)).subscribe(() => then());
  }

  private change(status: PurchaseOrderStatus, done: string): void {
    const order = this.order;
    if (!order || this.busy) {
      return;
    }
    this.busy = true;
    this.purchases.changeStatus(order.id, status).subscribe({
      next: updated => {
        this.busy = false;
        this.order = updated;
        this.snackBar.open(done, 'OK', { duration: 4000 });
      },
      error: (error: unknown) => {
        this.busy = false;
        this.snackBar.open(extractErrorMessage(error, 'Changement impossible.'), 'OK', { duration: 5000 });
        this.load();
      }
    });
  }
}
