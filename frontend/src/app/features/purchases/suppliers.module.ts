import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { SharedModule } from '../../shared/shared.module';
import { SupplierFormComponent } from './supplier-form/supplier-form.component';
import { SupplierListComponent } from './supplier-list/supplier-list.component';

const routes: Routes = [
  { path: '', component: SupplierListComponent },
  { path: 'new', component: SupplierFormComponent },
  { path: ':id/edit', component: SupplierFormComponent }
];

/** The suppliers the purchase orders go to (ADMIN and MANAGER). */
@NgModule({
  declarations: [SupplierListComponent, SupplierFormComponent],
  imports: [SharedModule, RouterModule.forChild(routes)]
})
export class SuppliersModule {}
