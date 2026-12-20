import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { SharedModule } from '../../shared/shared.module';
import { ExtendQuoteDialogComponent } from './extend-quote-dialog/extend-quote-dialog.component';
import { QuoteDetailComponent } from './quote-detail/quote-detail.component';
import { QuoteFormComponent } from './quote-form/quote-form.component';
import { QuoteListComponent } from './quote-list/quote-list.component';

/** Every role makes and handles quotes; an employee only his own, as the API decides. */
export const quoteRoutes: Routes = [
  { path: '', component: QuoteListComponent },
  { path: 'new', component: QuoteFormComponent },
  { path: ':id', component: QuoteDetailComponent },
  { path: ':id/edit', component: QuoteFormComponent }
];

@NgModule({
  declarations: [QuoteListComponent, QuoteDetailComponent, QuoteFormComponent, ExtendQuoteDialogComponent],
  imports: [SharedModule, RouterModule.forChild(quoteRoutes)]
})
export class QuotesModule {}
