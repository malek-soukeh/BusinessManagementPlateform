import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { SharedModule } from '../../shared/shared.module';
import { CompanySettingsComponent } from './company-settings.component';

const routes: Routes = [{ path: '', component: CompanySettingsComponent }];

/** The seller printed on the documents (ADMIN only). */
@NgModule({
  declarations: [CompanySettingsComponent],
  imports: [SharedModule, RouterModule.forChild(routes)]
})
export class CompanySettingsModule {}
