import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { roleGuard } from '../../core/guards/role.guard';

import { SharedModule } from '../../shared/shared.module';
import { CourierCashComponent } from './courier-cash/courier-cash.component';
import { DeliveryListComponent } from './delivery-list/delivery-list.component';
import { HandoverDialogComponent } from './handover-dialog/handover-dialog.component';
import { RefusalDialogComponent } from './refusal-dialog/refusal-dialog.component';

const routes: Routes = [
  { path: '', component: DeliveryListComponent },
  { path: 'cash', component: CourierCashComponent, canActivate: [roleGuard(['ADMIN', 'MANAGER'])] }
];

@NgModule({
  declarations: [DeliveryListComponent, RefusalDialogComponent, CourierCashComponent, HandoverDialogComponent],
  imports: [SharedModule, RouterModule.forChild(routes)]
})
export class DeliveriesModule {}
