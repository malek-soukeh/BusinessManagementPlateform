import { Component, OnInit, inject } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { filter, forkJoin } from 'rxjs';

import { CashHandover, CashItem, CourierCash } from '../../../core/models/courier-cash.models';
import { PAYMENT_METHOD_LABELS } from '../../../core/models/payment.models';
import { CourierCashService } from '../../../core/services/courier-cash.service';
import { extractErrorMessage } from '../../../core/utils/http-error.util';
import { HandoverDialogComponent } from '../handover-dialog/handover-dialog.component';

/** What each courier must hand over, and the handovers received. */
@Component({
  selector: 'app-courier-cash',
  templateUrl: './courier-cash.component.html',
  styleUrls: ['./courier-cash.component.scss']
})
export class CourierCashComponent implements OnInit {
  private readonly service = inject(CourierCashService);
  private readonly dialog = inject(MatDialog);
  private readonly snackBar = inject(MatSnackBar);

  couriers: CourierCash[] = [];
  handovers: CashHandover[] = [];
  loading = true;
  error: string | null = null;

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading = true;
    this.error = null;
    forkJoin({ pending: this.service.pending(), history: this.service.history(0, 20) }).subscribe({
      next: ({ pending, history }) => {
        this.couriers = pending;
        this.handovers = history.content;
        this.loading = false;
      },
      error: (error: unknown) => {
        this.loading = false;
        this.error = extractErrorMessage(error, 'Impossible de charger les encaissements.');
      }
    });
  }

  receive(cash: CourierCash): void {
    this.dialog
      .open<HandoverDialogComponent, CourierCash, boolean>(HandoverDialogComponent, {
        data: cash, width: '460px', maxWidth: '95vw'
      })
      .afterClosed()
      .pipe(filter(done => done === true))
      .subscribe(() => {
        this.snackBar.open(`Remise de ${cash.courierName} reçue.`, 'OK', { duration: 4000 });
        this.load();
      });
  }

  label(item: CashItem): string {
    const method = PAYMENT_METHOD_LABELS[item.method];
    return item.kind === 'REFUND' ? `Remboursement (${method.toLowerCase()})` : method;
  }

  trackByCourier(_index: number, cash: CourierCash): number {
    return cash.courierId;
  }
}
