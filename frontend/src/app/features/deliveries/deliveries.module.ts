import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { SharedModule } from '../../shared/shared.module';
import { CompleteDeliveryDialogComponent } from './complete-delivery-dialog/complete-delivery-dialog.component';
import { DeliveryListComponent } from './delivery-list/delivery-list.component';

const routes: Routes = [{ path: '', component: DeliveryListComponent }];

@NgModule({
  declarations: [DeliveryListComponent, CompleteDeliveryDialogComponent],
  imports: [SharedModule, RouterModule.forChild(routes)]
})
export class DeliveriesModule {}
