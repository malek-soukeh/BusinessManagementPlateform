import { Component, OnInit, inject } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { forkJoin, of } from 'rxjs';

import { Courier, Delivery } from '../../../core/models/delivery.models';
import { Order } from '../../../core/models/order.models';
import { CustomerService } from '../../../core/services/customer.service';
import { DeliveryService } from '../../../core/services/delivery.service';
import { extractErrorMessage } from '../../../core/utils/http-error.util';

export interface AssignDeliveryData {
  order: Order;
  /** The delivery to change, null for a first choice. */
  delivery: Delivery | null;
}

/** Chooses the courier, the address and the day of a delivery. Closes with the delivery, or nothing. */
@Component({
  selector: 'app-assign-delivery-dialog',
  templateUrl: './assign-delivery-dialog.component.html',
  styles: [`
    .summary { margin: 0 0 16px; }
    mat-form-field { width: 100%; }
    .row { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
    .form-error { margin: 0; color: var(--app-danger); font-size: 14px; }
    button mat-spinner { display: inline-block; margin-right: 8px; }
    @media (max-width: 480px) { .row { grid-template-columns: 1fr; gap: 0; } }
  `]
})
export class AssignDeliveryDialogComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly deliveries = inject(DeliveryService);
  private readonly customers = inject(CustomerService);
  private readonly dialogRef = inject<MatDialogRef<AssignDeliveryDialogComponent, Delivery>>(MatDialogRef);
  readonly data = inject<AssignDeliveryData>(MAT_DIALOG_DATA);

  couriers: Courier[] = [];
  loading = true;
  loadFailed = false;
  saving = false;
  errorMessage: string | null = null;

  readonly form = this.fb.group({
    courierId: this.fb.control<number | null>(null, Validators.required),
    address: this.fb.nonNullable.control('', [Validators.required, Validators.pattern(/\S/), Validators.maxLength(255)]),
    phone: this.fb.nonNullable.control('', Validators.maxLength(20)),
    plannedDate: this.fb.nonNullable.control(''),
    note: this.fb.nonNullable.control('', Validators.maxLength(500))
  });

  ngOnInit(): void {
    const delivery = this.data.delivery;
    // A first delivery starts from the address and the phone of the customer.
    forkJoin({
      couriers: this.deliveries.couriers(),
      contact: delivery ? of(delivery) : this.customers.get(this.data.order.customerId)
    }).subscribe({
      next: ({ couriers, contact }) => {
        this.couriers = couriers;
        this.loading = false;
        // A courier deactivated since then is no longer in the list: another one must be chosen.
        const current = couriers.some(courier => courier.id === delivery?.courierId) ? delivery?.courierId : null;
        this.form.setValue({
          courierId: current ?? null,
          address: contact.address ?? '',
          phone: contact.phone ?? '',
          plannedDate: delivery?.plannedDate ?? '',
          note: delivery?.note ?? ''
        });
      },
      error: (error: unknown) => {
        this.loading = false;
        this.loadFailed = true;
        this.errorMessage = extractErrorMessage(error, 'Impossible de charger les livreurs.');
      }
    });
  }

  submit(): void {
    const value = this.form.getRawValue();
    if (this.form.invalid || value.courierId === null || this.saving) {
      this.form.markAllAsTouched();
      return;
    }
    this.saving = true;
    this.errorMessage = null;
    this.deliveries.assign(this.data.order.id, {
      courierId: value.courierId,
      address: value.address.trim(),
      phone: value.phone.trim() || null,
      plannedDate: value.plannedDate || null,
      note: value.note.trim() || null
    }).subscribe({
      next: delivery => this.dialogRef.close(delivery),
      error: (error: unknown) => {
        this.saving = false;
        this.errorMessage = extractErrorMessage(error, 'La livraison n\'a pas pu être enregistrée. Réessayez.');
      }
    });
  }
}
