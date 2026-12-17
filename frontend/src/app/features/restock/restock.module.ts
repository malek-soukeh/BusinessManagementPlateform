import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { SharedModule } from '../../shared/shared.module';
import { RestockComponent } from './restock.component';

const routes: Routes = [{ path: '', component: RestockComponent }];

@NgModule({
  declarations: [RestockComponent],
  imports: [SharedModule, RouterModule.forChild(routes)]
})
export class RestockModule {}
