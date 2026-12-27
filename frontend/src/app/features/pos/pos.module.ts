import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { SharedModule } from '../../shared/shared.module';
import { CancelSaleDialogComponent } from './cancel-sale-dialog/cancel-sale-dialog.component';
import { CashRegisterComponent } from './cash-register/cash-register.component';
import { LineEditorDialogComponent } from './line-editor-dialog/line-editor-dialog.component';
import { ReceiptDialogComponent } from './receipt-dialog/receipt-dialog.component';
import { SaleListComponent } from './sale-list/sale-list.component';
import { TenderDialogComponent } from './tender-dialog/tender-dialog.component';

const routes: Routes = [
  { path: '', component: CashRegisterComponent },
  { path: 'sales', component: SaleListComponent }
];

/** The cash register and its sales. */
@NgModule({
  declarations: [
    CashRegisterComponent, SaleListComponent, ReceiptDialogComponent, CancelSaleDialogComponent, LineEditorDialogComponent,
    TenderDialogComponent
  ],
  imports: [SharedModule, RouterModule.forChild(routes)]
})
export class PosModule {}
