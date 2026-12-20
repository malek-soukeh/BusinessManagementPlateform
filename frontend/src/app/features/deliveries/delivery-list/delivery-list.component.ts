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
import { CompleteDeliveryDialogComponent } from '../complete-delivery-dialog/complete-delivery-dialog.component';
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
  private readonly auth = inject(AuthService);
  private readonly dialog = inject(MatDialog);
  private readonly snackBar = inject(MatSnackBar);
  private readonly refresh = new Subscription();
  private request?: Subscription;

  readonly isCourier = this.auth.hasAnyRole(['COURIER']);
  readonly pageSize = 20;

  deliveries: Delivery[] = [];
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
      .open<CompleteDeliveryDialogComponent, Delivery, Delivery>(CompleteDeliveryDialogComponent, {
        data: delivery, width: '440px', maxWidth: '95vw'
      })
      .afterClosed()
      .pipe(filter((done): done is Delivery => !!done))
      .subscribe(() => this.done(`Commande ${delivery.orderNumber} : livrée.`));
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
