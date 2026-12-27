import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { SharedModule } from '../../shared/shared.module';
import { PurchaseDetailComponent } from './purchase-detail/purchase-detail.component';
import { PurchaseFormComponent } from './purchase-form/purchase-form.component';
import { PurchaseListComponent } from './purchase-list/purchase-list.component';
import { ReceiveDialogComponent } from './receive-dialog/receive-dialog.component';

const routes: Routes = [
  { path: '', component: PurchaseListComponent },
  { path: 'new', component: PurchaseFormComponent },
  { path: ':id', component: PurchaseDetailComponent },
  { path: ':id/edit', component: PurchaseFormComponent }
];

/** Purchases: the purchase orders to the suppliers and their receptions (ADMIN and MANAGER). */
@NgModule({
  declarations: [
    PurchaseListComponent, PurchaseFormComponent, PurchaseDetailComponent, ReceiveDialogComponent
  ],
  imports: [SharedModule, RouterModule.forChild(routes)]
})
export class PurchasesModule {}
