import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { roleGuard } from '../../core/guards/role.guard';
import { SharedModule } from '../../shared/shared.module';
import { CancelPaymentDialogComponent } from './cancel-payment-dialog/cancel-payment-dialog.component';
import { InvoiceCreditNotesComponent } from './invoice-credit-notes/invoice-credit-notes.component';
import { InvoiceDetailComponent } from './invoice-detail/invoice-detail.component';
import { InvoiceFormComponent } from './invoice-form/invoice-form.component';
import { InvoiceListComponent } from './invoice-list/invoice-list.component';
import { InvoiceRemindersComponent } from './invoice-reminders/invoice-reminders.component';
import { PaymentDialogComponent } from './payment-dialog/payment-dialog.component';
import { ReturnDialogComponent } from './return-dialog/return-dialog.component';

/** Every role reads the invoices; only ADMIN and MANAGER create them, as the API decides. */
export const invoiceRoutes: Routes = [
  { path: '', component: InvoiceListComponent },
  { path: 'new', component: InvoiceFormComponent, canActivate: [roleGuard(['ADMIN', 'MANAGER'])] },
  { path: ':id', component: InvoiceDetailComponent }
];

@NgModule({
  declarations: [
    InvoiceListComponent, InvoiceDetailComponent, InvoiceFormComponent, PaymentDialogComponent, InvoiceRemindersComponent,
    InvoiceCreditNotesComponent, CancelPaymentDialogComponent, ReturnDialogComponent
  ],
  imports: [SharedModule, RouterModule.forChild(invoiceRoutes)]
})
export class InvoicesModule {}
