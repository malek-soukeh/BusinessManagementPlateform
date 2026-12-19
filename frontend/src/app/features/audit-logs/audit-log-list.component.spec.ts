import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed, fakeAsync, flush, tick } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { RouterTestingModule } from '@angular/router/testing';
import { Observable, of, throwError } from 'rxjs';

import { AuditLog } from '../../core/models/audit-log.models';
import { Page } from '../../core/models/page.models';
import { AuditLogService } from '../../core/services/audit-log.service';
import { SharedModule } from '../../shared/shared.module';
import { AuditLogListComponent } from './audit-log-list.component';

describe('AuditLogListComponent', () => {
  const order: AuditLog = {
    id: 2, userEmail: 'admin@techdistrib.tn', action: 'CREATE_ORDER', entityType: 'ORDER', entityId: 5,
    entityLabel: 'ORD-2026-000005', httpMethod: 'POST', path: '/api/orders', details: null,
    createdAt: '2026-10-31T10:15:30Z'
  };
  const refusedLogin: AuditLog = {
    id: 1, userEmail: 'intrus@example.tn', action: 'LOGIN_FAILED', entityType: null, entityId: null,
    entityLabel: null, httpMethod: 'POST', path: '/api/auth/login', details: null,
    createdAt: '2026-10-31T09:00:00Z'
  };
  const page = (content: AuditLog[], total = content.length): Page<AuditLog> =>
    ({ content, page: 0, size: 20, totalElements: total, totalPages: 1 });

  let service: jasmine.SpyObj<AuditLogService>;

  function create(result: Observable<Page<AuditLog>> = of(page([order, refusedLogin]))): ComponentFixture<AuditLogListComponent> {
    service = jasmine.createSpyObj<AuditLogService>('AuditLogService', ['list']);
    service.list.and.returnValue(result);
    TestBed.configureTestingModule({
      declarations: [AuditLogListComponent],
      imports: [SharedModule, NoopAnimationsModule, RouterTestingModule],
      providers: [{ provide: AuditLogService, useValue: service }]
    });
    const fixture = TestBed.createComponent(AuditLogListComponent);
    fixture.detectChanges();
    return fixture;
  }

  const text = (fixture: ComponentFixture<AuditLogListComponent>) =>
    (fixture.nativeElement.textContent as string).replace(/\s+/g, ' ');

  const lastQuery = () => service.list.calls.mostRecent().args[0];

  it('asks the first page of 20 entries without filter', () => {
    create();

    expect(service.list).toHaveBeenCalledOnceWith({
      q: '', action: '', entityType: '', from: '', to: '', page: 0, size: 20
    });
  });

  it('shows the entries with French labels', () => {
    const fixture = create();

    expect(fixture.nativeElement.querySelectorAll('tr[mat-row]').length).toBe(2);
    expect(text(fixture)).toContain('Création de commande');
    expect(text(fixture)).toContain('ORD-2026-000005');
    expect(text(fixture)).toContain('admin@techdistrib.tn');
    expect(text(fixture)).toContain('Échec de connexion');
    expect(text(fixture)).toContain('intrus@example.tn');
    expect(text(fixture)).toContain('POST /api/orders');
    expect(text(fixture)).toContain('2 entrée(s)');
  });

  it('says in French which status was given', () => {
    const confirmed: AuditLog = {
      ...order, action: 'UPDATE_ORDER', httpMethod: 'PATCH', path: '/api/orders/5/status', details: 'status=CONFIRMED'
    };
    const accepted: AuditLog = {
      ...confirmed, id: 3, action: 'UPDATE_QUOTE', entityType: 'QUOTE', entityLabel: 'DEV-2026-00003', details: 'status=ACCEPTED'
    };
    const content = text(create(of(page([confirmed, accepted]))));

    expect(content).toContain('Nouveau statut : Confirmée');
    expect(content).toContain('Modification de devis');
    expect(content).toContain('Nouveau statut : Accepté');
    expect(content).not.toContain('status=');
  });

  it('searches once the typing has paused, from the first page', fakeAsync(() => {
    const fixture = create();
    fixture.componentInstance.onPage({ pageIndex: 3, pageSize: 20, length: 100, previousPageIndex: 0 });
    service.list.calls.reset();

    fixture.componentInstance.search.setValue(' intrus ');
    tick(299);
    expect(service.list).not.toHaveBeenCalled();
    tick(1);

    expect(service.list).toHaveBeenCalledTimes(1);
    expect(lastQuery().q).toBe('intrus');
    expect(lastQuery().page).toBe(0);
    flush();
  }));

  it('filters by action and by type of record, from the first page', () => {
    const fixture = create();
    fixture.componentInstance.onPage({ pageIndex: 2, pageSize: 50, length: 300, previousPageIndex: 0 });

    fixture.componentInstance.onActionChange('LOGIN_FAILED');
    expect(lastQuery()).toEqual(jasmine.objectContaining({ action: 'LOGIN_FAILED', page: 0, size: 50 }));

    fixture.componentInstance.onEntityTypeChange('USER');
    expect(lastQuery()).toEqual(jasmine.objectContaining({ action: 'LOGIN_FAILED', entityType: 'USER', page: 0 }));
  });

  it('filters by dates', () => {
    const fixture = create();

    fixture.componentInstance.from.setValue('2026-10-01');
    expect(lastQuery()).toEqual(jasmine.objectContaining({ from: '2026-10-01', page: 0 }));

    fixture.componentInstance.to.setValue('2026-10-31');
    expect(lastQuery()).toEqual(jasmine.objectContaining({ from: '2026-10-01', to: '2026-10-31' }));
  });

  it('changes the page', () => {
    const fixture = create(of(page([order], 45)));

    fixture.componentInstance.onPage({ pageIndex: 1, pageSize: 20, length: 45, previousPageIndex: 0 });

    expect(lastQuery()).toEqual(jasmine.objectContaining({ page: 1, size: 20 }));
  });

  it('resets every filter with a single request', () => {
    const fixture = create();
    fixture.componentInstance.onActionChange('LOGIN');
    fixture.componentInstance.from.setValue('2026-10-01');
    fixture.componentInstance.search.setValue('x', { emitEvent: false });
    expect(fixture.componentInstance.hasFilters).toBeTrue();
    service.list.calls.reset();

    fixture.componentInstance.resetFilters();

    expect(service.list).toHaveBeenCalledOnceWith({
      q: '', action: '', entityType: '', from: '', to: '', page: 0, size: 20
    });
    expect(fixture.componentInstance.search.value).toBe('');
    expect(fixture.componentInstance.from.value).toBe('');
    expect(fixture.componentInstance.hasFilters).toBeFalse();
  });

  it('explains an empty journal, and an empty result of the filters', () => {
    const fixture = create(of(page([])));
    expect(text(fixture)).toContain('Le journal est vide');

    fixture.componentInstance.search.setValue('zzz', { emitEvent: false });
    fixture.detectChanges();
    expect(text(fixture)).toContain('Aucune entrée trouvée');
  });

  it('shows the error and reloads on demand', () => {
    const fixture = create(throwError(() => new HttpErrorResponse({ status: 0 })));

    expect(fixture.nativeElement.querySelector('.error-panel').textContent).toContain('Serveur injoignable');

    service.list.and.returnValue(of(page([order])));
    fixture.nativeElement.querySelector('.error-panel button').click();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.error-panel')).toBeNull();
    expect(text(fixture)).toContain('Création de commande');
  });
});
