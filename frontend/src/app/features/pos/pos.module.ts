import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { SharedModule } from '../../shared/shared.module';
import { CancelSaleDialogComponent } from './cancel-sale-dialog/cancel-sale-dialog.component';
import { CashRegisterComponent } from './cash-register/cash-register.component';
import { ReceiptDialogComponent } from './receipt-dialog/receipt-dialog.component';
import { SaleListComponent } from './sale-list/sale-list.component';

const routes: Routes = [
  { path: '', component: CashRegisterComponent },
  { path: 'sales', component: SaleListComponent }
];

/** The cash register and its sales. */
@NgModule({
  declarations: [CashRegisterComponent, SaleListComponent, ReceiptDialogComponent, CancelSaleDialogComponent],
  imports: [SharedModule, RouterModule.forChild(routes)]
})
export class PosModule {}
