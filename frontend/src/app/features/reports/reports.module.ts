import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { NgChartsModule } from 'ng2-charts';

import { SharedModule } from '../../shared/shared.module';
import { ReportsComponent } from './reports.component';

const routes: Routes = [{ path: '', component: ReportsComponent }];

/** Chart.js is only imported here (and in the dashboard): it stays out of the initial bundle. */
@NgModule({
  declarations: [ReportsComponent],
  imports: [SharedModule, NgChartsModule, RouterModule.forChild(routes)]
})
export class ReportsModule {}
