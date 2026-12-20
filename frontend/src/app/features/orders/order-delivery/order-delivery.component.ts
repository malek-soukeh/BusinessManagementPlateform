import { Component, EventEmitter, Input, OnChanges, Output, SimpleChanges, inject } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { filter } from 'rxjs';

import { DELIVERY_FAILURE_LABELS, Delivery } from '../../../core/models/delivery.models';
import { Order } from '../../../core/models/order.models';
import { DeliveryService } from '../../../core/services/delivery.service';
import { extractErrorMessage } from '../../../core/utils/http-error.util';
import {
  FailDeliveryData, FailDeliveryDialogComponent
} from '../../../shared/components/fail-delivery-dialog/fail-delivery-dialog.component';
import { AssignDeliveryData, AssignDeliveryDialogComponent } from '../assign-delivery-dialog/assign-delivery-dialog.component';

/** The delivery of an order: its courier, its progress, and the choice of the courier by a manager. */
@Component({
  selector: 'app-order-delivery',
  templateUrl: './order-delivery.component.html',
  styleUrls: ['./order-delivery.component.scss']
})
export class OrderDeliveryComponent implements OnChanges {
  private readonly deliveries = inject(DeliveryService);
  private readonly dialog = inject(MatDialog);
  private readonly snackBar = inject(MatSnackBar);

  @Input({ required: true }) order!: Order;
  /** Administrators and managers choose the courier (the API refuses the others). */
  @Input() canManage = false;
  /** The order itself changed: the page must read it again. */
  @Output() readonly changed = new EventEmitter<void>();

  delivery: Delivery | null = null;
  loading = true;
  error: string | null = null;

  get canAssign(): boolean {
    return this.canManage && !this.loading && this.error === null
      && (this.order.status === 'CONFIRMED' || this.order.status === 'SHIPPED');
  }

  /** Read again when the order changes: its status dates the delivery. */
  ngOnChanges(changes: SimpleChanges): void {
    if (changes['order']) {
      this.load();
    }
  }

  /** The last attempt failed: the manager plans it again, or cancels the order. */
  get failure(): string | null {
    const reason = this.delivery?.failureReason;
    return reason && this.order.status === 'CONFIRMED' ? DELIVERY_FAILURE_LABELS[reason] : null;
  }

  load(): void {
    this.loading = true;
    this.error = null;
    this.deliveries.findByOrder(this.order.id).subscribe({
      next: delivery => {
        this.delivery = delivery;
        this.loading = false;
      },
      error: (error: unknown) => {
        this.loading = false;
        this.error = extractErrorMessage(error, 'Impossible de charger la livraison.');
      }
    });
  }

  /** For a courier who forgot, or an order shipped without any courier. */
  get canFail(): boolean {
    return this.canManage && !this.loading && this.error === null && this.order.status === 'SHIPPED';
  }

  fail(): void {
    const order = this.order;
    this.dialog
      .open<FailDeliveryDialogComponent, FailDeliveryData, boolean>(FailDeliveryDialogComponent, {
        data: {
          orderNumber: order.orderNumber,
          customerName: order.customerName,
          hint: 'La commande redevient « Confirmée » : replanifiez-la, ou annulez-la pour rendre le stock.',
          send: (reason, note) => this.deliveries.failByManager(order.id, reason, note)
        },
        width: '440px', maxWidth: '95vw'
      })
      .afterClosed()
      .pipe(filter(failed => failed === true))
      .subscribe(() => {
        this.snackBar.open(`Commande ${order.orderNumber} : échec enregistré.`, 'OK', { duration: 4000 });
        this.changed.emit();
      });
  }

  assign(): void {
    this.dialog
      .open<AssignDeliveryDialogComponent, AssignDeliveryData, Delivery>(AssignDeliveryDialogComponent, {
        data: { order: this.order, delivery: this.delivery }, width: '520px', maxWidth: '95vw'
      })
      .afterClosed()
      .pipe(filter((saved): saved is Delivery => !!saved))
      .subscribe(saved => {
        this.delivery = saved;
        this.snackBar.open(`Livraison confiée à ${saved.courierName}.`, 'OK', { duration: 4000 });
      });
  }
}
