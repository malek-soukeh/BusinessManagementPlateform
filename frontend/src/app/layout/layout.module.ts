import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { roleGuard } from '../core/guards/role.guard';
import { SharedModule } from '../shared/shared.module';
import { NotFoundComponent } from './not-found/not-found.component';
import { ShellComponent } from './shell/shell.component';

/** Everyone but the courier and the cashier: the API refuses them these pages. */
const staffGuard = roleGuard(['ADMIN', 'MANAGER', 'EMPLOYEE']);

/** Every page of a logged-in user lives under the shell. New feature modules are added as children. */
export const layoutRoutes: Routes = [
  {
    path: '',
    component: ShellComponent,
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'dashboard' },
      {
        path: 'dashboard',
        canActivate: [staffGuard],
        loadChildren: () => import('../features/dashboard/dashboard.module').then(m => m.DashboardModule)
      },
      {
        path: 'customers',
        canActivate: [staffGuard],
        loadChildren: () => import('../features/customers/customers.module').then(m => m.CustomersModule)
      },
      {
        path: 'products',
        canActivate: [staffGuard],
        loadChildren: () => import('../features/products/products.module').then(m => m.ProductsModule)
      },
      {
        path: 'inventory',
        canActivate: [staffGuard],
        loadChildren: () => import('../features/inventory/inventory.module').then(m => m.InventoryModule)
      },
      {
        path: 'quotes',
        canActivate: [staffGuard],
        loadChildren: () => import('../features/quotes/quotes.module').then(m => m.QuotesModule)
      },
      {
        path: 'orders',
        canActivate: [staffGuard],
        loadChildren: () => import('../features/orders/orders.module').then(m => m.OrdersModule)
      },
      {
        path: 'invoices',
        canActivate: [staffGuard],
        loadChildren: () => import('../features/invoices/invoices.module').then(m => m.InvoicesModule)
      },
      {
        path: 'pos',
        canActivate: [roleGuard(['ADMIN', 'MANAGER', 'CASHIER'])],
        loadChildren: () => import('../features/pos/pos.module').then(m => m.PosModule)
      },
      {
        path: 'deliveries',
        canActivate: [roleGuard(['ADMIN', 'MANAGER', 'COURIER'])],
        loadChildren: () => import('../features/deliveries/deliveries.module').then(m => m.DeliveriesModule)
      },
      {
        path: 'categories',
        canActivate: [roleGuard(['ADMIN', 'MANAGER'])],
        loadChildren: () => import('../features/categories/categories.module').then(m => m.CategoriesModule)
      },
      {
        path: 'restock',
        canActivate: [roleGuard(['ADMIN', 'MANAGER'])],
        loadChildren: () => import('../features/restock/restock.module').then(m => m.RestockModule)
      },
      {
        path: 'purchases',
        canActivate: [roleGuard(['ADMIN', 'MANAGER'])],
        loadChildren: () => import('../features/purchases/purchases.module').then(m => m.PurchasesModule)
      },
      {
        path: 'suppliers',
        canActivate: [roleGuard(['ADMIN', 'MANAGER'])],
        loadChildren: () => import('../features/purchases/suppliers.module').then(m => m.SuppliersModule)
      },
      {
        path: 'reports',
        canActivate: [roleGuard(['ADMIN', 'MANAGER'])],
        loadChildren: () => import('../features/reports/reports.module').then(m => m.ReportsModule)
      },
      {
        path: 'company-settings',
        canActivate: [roleGuard(['ADMIN'])],
        loadChildren: () => import('../features/company-settings/company-settings.module').then(m => m.CompanySettingsModule)
      },
      {
        path: 'users',
        canActivate: [roleGuard(['ADMIN'])],
        loadChildren: () => import('../features/users/users.module').then(m => m.UsersModule)
      },
      {
        path: 'audit-logs',
        canActivate: [roleGuard(['ADMIN', 'MANAGER'])],
        loadChildren: () => import('../features/audit-logs/audit-logs.module').then(m => m.AuditLogsModule)
      },
      {
        path: 'profile',
        loadChildren: () => import('../features/profile/profile.module').then(m => m.ProfileModule)
      },
      { path: '**', component: NotFoundComponent }
    ]
  }
];

@NgModule({
  declarations: [ShellComponent, NotFoundComponent],
  imports: [SharedModule, RouterModule.forChild(layoutRoutes)]
})
export class LayoutModule {}
