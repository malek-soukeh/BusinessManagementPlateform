import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { NgChartsModule } from 'ng2-charts';

import { SharedModule } from '../../shared/shared.module';
import { CashForecastComponent } from './cash-forecast.component';

const routes: Routes = [{ path: '', component: CashForecastComponent }];

/** Chart.js is only loaded with this page (lazy module), like on the reports. */
@NgModule({
  declarations: [CashForecastComponent],
  imports: [SharedModule, NgChartsModule, RouterModule.forChild(routes)]
})
export class CashForecastModule {}
