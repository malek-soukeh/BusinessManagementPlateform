import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { PageEvent } from '@angular/material/paginator';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Subscription, filter, interval, switchMap, tap } from 'rxjs';

import {
  DELIVERY_FAILURE_LABELS, DELIVERY_STATUS_LABELS, DELIVERY_STATUS_TONES, Delivery, DeliveryStatus
} from '../../../core/models/delivery.models';
import { todayIso } from '../../../core/models/invoice.models';
import { AuthService } from '../../../core/services/auth.service';
import { DeliveryService } from '../../../core/services/delivery.service';
import { extractErrorMessage } from '../../../core/utils/http-error.util';
import {
  ConfirmDialogComponent, ConfirmDialogData
} from '../../../shared/components/confirm-dialog/confirm-dialog.component';
import {
  CompleteDeliveryData, CompleteDeliveryDialogComponent
} from '../../../shared/components/complete-delivery-dialog/complete-delivery-dialog.component';
import {
  ReturnDialogComponent, ReturnDialogData
} from '../../../shared/components/return-dialog/return-dialog.component';
import { CreditNote } from '../../../core/models/invoice.models';
import { CourierCash } from '../../../core/models/courier-cash.models';
import { CourierCashService } from '../../../core/services/courier-cash.service';
import { RefusalDialogComponent } from '../refusal-dialog/refusal-dialog.component';
import {
  FailDeliveryData, FailDeliveryDialogComponent
} from '../../../shared/components/fail-delivery-dialog/fail-delivery-dialog.component';

/** A new delivery appears without reloading the page, at most this long after it was assigned. */
export const REFRESH_MS = 30_000;

/**
 * The deliveries, as cards that fit a phone. A courier sees his own and moves them; an administrator or a
 * manager sees them all, to follow them.
 */
@Component({
  selector: 'app-delivery-list',
  templateUrl: './delivery-list.component.html',
  styleUrls: ['./delivery-list.component.scss']
})
export class DeliveryListComponent implements OnInit, OnDestroy {
  private readonly service = inject(DeliveryService);
  private readonly courierCash = inject(CourierCashService);
  private readonly auth = inject(AuthService);
  private readonly dialog = inject(MatDialog);
  private readonly snackBar = inject(MatSnackBar);
  private readonly refresh = new Subscription();
  private request?: Subscription;

  readonly isCourier = this.auth.hasAnyRole(['COURIER']);
  readonly pageSize = 20;

  deliveries: Delivery[] = [];
  /** What the connected courier must hand over. */
  cash: CourierCash | null = null;
  delivered = false;
  page = 0;
  total = 0;
  loading = true;
  error: string | null = null;
  /** The delivery being moved. */
  busyId: number | null = null;
  actionError: string | null = null;

  ngOnInit(): void {
    this.load();
    this.refresh.add(interval(REFRESH_MS)
      .pipe(filter(() => !this.loading && this.busyId === null && !document.hidden))
      .subscribe(() => this.load(true)));
  }

  ngOnDestroy(): void {
    this.refresh.unsubscribe();
    this.request?.unsubscribe();
  }

  /** Silent: the cards stay while the list is read again, and a failure is left to the next time. */
  load(silent = false): void {
    this.request?.unsubscribe();
    if (!silent) {
      this.loading = true;
      this.error = null;
    }
    if (this.isCourier) {
      this.courierCash.mine().subscribe({ next: cash => (this.cash = cash), error: () => undefined });
    }
    this.request = this.service.list(this.delivered, this.page, this.pageSize).subscribe({
      next: result => {
        this.deliveries = result.content;
        this.total = result.totalElements;
        this.loading = false;
        this.error = null;
      },
      error: (error: unknown) => {
        this.loading = false;
        if (!silent) {
          this.error = extractErrorMessage(error, 'Impossible de charger les livraisons.');
        }
      }
    });
  }

  show(delivered: boolean): void {
    if (this.delivered === delivered) {
      return;
    }
    this.delivered = delivered;
    this.page = 0;
    this.deliveries = [];
    this.actionError = null;
    this.load();
  }

  onPage(event: PageEvent): void {
    this.page = event.pageIndex;
    this.load();
  }

  statusLabel(status: DeliveryStatus): string {
    return DELIVERY_STATUS_LABELS[status];
  }

  statusTone(status: DeliveryStatus): string {
    return `tone-${DELIVERY_STATUS_TONES[status]}`;
  }

  /** The planned day is past and the goods are not delivered. */
  isLate(delivery: Delivery): boolean {
    return delivery.status !== 'DELIVERED' && delivery.plannedDate !== null && delivery.plannedDate < todayIso();
  }

  trackById(_index: number, delivery: Delivery): number {
    return delivery.id;
  }

  start(delivery: Delivery): void {
    const data: ConfirmDialogData = {
      title: 'Partir en livraison',
      message: `La commande ${delivery.orderNumber} sera marquée expédiée : elle ne pourra plus être annulée.`,
      confirmLabel: 'Partir'
    };
    this.actionError = null;
    this.dialog
      .open<ConfirmDialogComponent, ConfirmDialogData, boolean>(ConfirmDialogComponent, { data })
      .afterClosed()
      .pipe(
        filter(confirmed => confirmed === true),
        tap(() => (this.busyId = delivery.id)),
        switchMap(() => this.service.start(delivery.id))
      )
      .subscribe({
        next: () => this.done(`Commande ${delivery.orderNumber} : en route.`),
        error: (error: unknown) => {
          this.busyId = null;
          this.actionError = extractErrorMessage(error, 'Le départ n\'a pas pu être enregistré. Réessayez.');
          this.load(true);
        }
      });
  }

  complete(delivery: Delivery): void {
    this.actionError = null;
    this.dialog
      .open<CompleteDeliveryDialogComponent, CompleteDeliveryData, boolean>(CompleteDeliveryDialogComponent, {
        data: {
          orderNumber: delivery.orderNumber,
          customerName: delivery.customerName,
          amountDue: delivery.amountDue ?? null,
          collect: (delivery.amountDue ?? 0) > 0,
          askRecipient: true,
          send: (recipient, method) => this.service.complete(delivery.id, recipient ?? '', method)
        },
        width: '440px', maxWidth: '95vw'
      })
      .afterClosed()
      .pipe(filter(done => done === true))
      .subscribe(() => this.done(`Commande ${delivery.orderNumber} : livrée.`));
  }

  /** The customer keeps only part of the goods at the door. */
  refuse(delivery: Delivery): void {
    this.actionError = null;
    this.dialog
      .open<RefusalDialogComponent, Delivery, Delivery>(RefusalDialogComponent, {
        data: delivery, width: '480px', maxWidth: '95vw'
      })
      .afterClosed()
      .pipe(filter((refused): refused is Delivery => !!refused))
      .subscribe(() => this.done(`Commande ${delivery.orderNumber} : refus enregistré, rapportez les articles refusés.`));
  }

  /** The customer gives goods back to the courier: the return is recorded on the invoice of the delivery. */
  recordReturn(delivery: Delivery): void {
    this.actionError = null;
    this.busyId = delivery.id;
    this.service.invoice(delivery.id).subscribe({
      next: invoice => {
        this.busyId = null;
        this.dialog
          .open<ReturnDialogComponent, ReturnDialogData, CreditNote>(ReturnDialogComponent, {
            data: { invoice, send: payload => this.service.createCreditNote(delivery.id, payload) },
            width: '560px', maxWidth: '95vw'
          })
          .afterClosed()
          .pipe(filter((note): note is CreditNote => !!note))
          .subscribe(note => this.done(`Retour enregistré : avoir ${note.creditNoteNumber}.`));
      },
      error: (error: unknown) => {
        this.busyId = null;
        this.actionError = extractErrorMessage(error, 'La facture de cette livraison n\'a pas pu être lue. Réessayez.');
      }
    });
  }

  fail(delivery: Delivery): void {
    this.actionError = null;
    this.dialog
      .open<FailDeliveryDialogComponent, FailDeliveryData, boolean>(FailDeliveryDialogComponent, {
        data: {
          orderNumber: delivery.orderNumber,
          customerName: delivery.customerName,
          hint: 'Rapportez la marchandise : le responsable replanifiera la livraison.',
          send: (reason, note) => this.service.fail(delivery.id, reason, note)
        },
        width: '440px', maxWidth: '95vw'
      })
      .afterClosed()
      .pipe(filter(failed => failed === true))
      .subscribe(() => this.done(`Commande ${delivery.orderNumber} : échec signalé.`));
  }

  /** Waiting to be planned again after a failure. */
  hasFailed(delivery: Delivery): boolean {
    return delivery.status === 'CONFIRMED' && delivery.failedAt !== null;
  }

  failureLabel(delivery: Delivery): string {
    return delivery.failureReason ? DELIVERY_FAILURE_LABELS[delivery.failureReason] : '';
  }

  private done(message: string): void {
    this.busyId = null;
    this.snackBar.open(message, 'OK', { duration: 4000 });
    this.load(true);
  }
}
