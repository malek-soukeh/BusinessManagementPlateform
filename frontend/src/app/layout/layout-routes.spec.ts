import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, CanActivateFn, Route, RouterStateSnapshot } from '@angular/router';
import { RouterTestingModule } from '@angular/router/testing';

import { Role } from '../core/models/auth.models';
import { AuthService } from '../core/services/auth.service';
import { layoutRoutes } from './layout.module';
import { NotFoundComponent } from './not-found/not-found.component';

/** The pages follow the rights of the API: a role that the API refuses is sent back to the dashboard. */
describe('layout routes', () => {
  function child(path: string): Route {
    const route = layoutRoutes[0].children?.find(candidate => candidate.path === path);
    if (!route) {
      throw new Error(`No route ${path}`);
    }
    return route;
  }

  /** Runs the guards of a page for a role: true when it may open it, otherwise where it is sent. */
  function open(path: string, role: Role): unknown[] {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      imports: [RouterTestingModule],
      providers: [{ provide: AuthService, useValue: { role, hasAnyRole: (roles: Role[]) => roles.includes(role) } }]
    });
    const guards = (child(path).canActivate ?? []) as CanActivateFn[];
    return guards.map(guard => TestBed.runInInjectionContext(() =>
      guard({} as ActivatedRouteSnapshot, { url: `/${path}` } as RouterStateSnapshot)));
  }

  it('opens the categories to an administrator and a manager', () => {
    expect(open('categories', 'ADMIN')).toEqual([true]);
    expect(open('categories', 'MANAGER')).toEqual([true]);
  });

  it('sends an employee back to the dashboard from the categories', () => {
    const [result] = open('categories', 'EMPLOYEE');

    expect(String(result)).toBe('/dashboard');
  });

  it('opens the company settings to an administrator only', () => {
    expect(open('company-settings', 'ADMIN')).toEqual([true]);
    expect(String(open('company-settings', 'MANAGER')[0])).toBe('/dashboard');
    expect(String(open('company-settings', 'EMPLOYEE')[0])).toBe('/dashboard');
  });

  it('opens the users to an administrator only', () => {
    expect(open('users', 'ADMIN')).toEqual([true]);
    expect(String(open('users', 'MANAGER')[0])).toBe('/dashboard');
    expect(String(open('users', 'EMPLOYEE')[0])).toBe('/dashboard');
  });

  const STAFF_PAGES = ['dashboard', 'customers', 'products', 'inventory', 'quotes', 'orders', 'invoices'];

  it('opens the daily pages to an employee, and the profile to every role', () => {
    for (const path of STAFF_PAGES) {
      expect(open(path, 'EMPLOYEE')).withContext(path).toEqual([true]);
    }
    expect(child('profile').canActivate).toBeUndefined();
  });

  it('keeps a courier to his deliveries', () => {
    expect(open('deliveries', 'COURIER')).toEqual([true]);
    expect(open('deliveries', 'MANAGER')).toEqual([true]);
    expect(String(open('deliveries', 'EMPLOYEE')[0])).toBe('/dashboard');
    for (const path of [...STAFF_PAGES, 'categories', 'restock', 'purchases', 'suppliers', 'reports', 'company-settings', 'users', 'audit-logs']) {
      expect(String(open(path, 'COURIER')[0])).withContext(path).toBe('/deliveries');
    }
  });

  it('keeps a cashier to the cash register', () => {
    expect(open('pos', 'CASHIER')).toEqual([true]);
    expect(open('pos', 'MANAGER')).toEqual([true]);
    expect(String(open('pos', 'EMPLOYEE')[0])).toBe('/dashboard');
    for (const path of [...STAFF_PAGES, 'deliveries', 'categories', 'restock', 'purchases', 'suppliers', 'reports', 'company-settings', 'users', 'audit-logs']) {
      expect(String(open(path, 'CASHIER')[0])).withContext(path).toBe('/pos');
    }
  });

  it('shows the not found page for an unknown address, as the last route', () => {
    const children = layoutRoutes[0].children ?? [];

    expect(children[children.length - 1].path).toBe('**');
    expect(children[children.length - 1].component).toBe(NotFoundComponent);
  });
});
