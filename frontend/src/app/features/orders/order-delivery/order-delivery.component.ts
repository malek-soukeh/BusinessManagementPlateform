import { Component, Input, OnChanges, SimpleChanges, inject } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { filter } from 'rxjs';

import { Delivery } from '../../../core/models/delivery.models';
import { Order } from '../../../core/models/order.models';
import { DeliveryService } from '../../../core/services/delivery.service';
import { extractErrorMessage } from '../../../core/utils/http-error.util';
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
