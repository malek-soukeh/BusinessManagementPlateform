import { registerLocaleData } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { RouterTestingModule } from '@angular/router/testing';
import { of, throwError } from 'rxjs';

import { Role } from '../../../core/models/auth.models';
import { Page } from '../../../core/models/page.models';
import { QuoteSummary } from '../../../core/models/quote.models';
import { AuthService } from '../../../core/services/auth.service';
import { QuoteService } from '../../../core/services/quote.service';
import { SharedModule } from '../../../shared/shared.module';
import { QuoteListComponent } from './quote-list.component';

registerLocaleData(localeFr);

describe('QuoteListComponent', () => {
  const quote = (id: number, changes: Partial<QuoteSummary> = {}): QuoteSummary => ({
    id, quoteNumber: `DEV-2026-0000${id}`, customerId: 3, customerName: 'Sami Trabelsi',
    issueDate: '2026-11-01', validUntil: '2099-12-01', status: 'SENT', totalAmount: 1000, totalWithTax: 1190,
    orderId: null, orderNumber: null, createdBy: 'employee@techdistrib.tn',
    ...changes
  });
  const page = (quotes: QuoteSummary[]): Page<QuoteSummary> => ({
    content: quotes, page: 0, size: 10, totalElements: quotes.length, totalPages: 1
  });

  let service: jasmine.SpyObj<QuoteService>;

  function create(role: Role = 'MANAGER', queryParams: Record<string, string> = {}): ComponentFixture<QuoteListComponent> {
    TestBed.configureTestingModule({
      declarations: [QuoteListComponent],
      imports: [SharedModule, NoopAnimationsModule, RouterTestingModule],
      providers: [
        { provide: QuoteService, useValue: service },
        { provide: AuthService, useValue: { hasAnyRole: (roles: Role[]) => roles.includes(role) } },
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap(queryParams) } } },
        { provide: LOCALE_ID, useValue: 'fr' }
      ]
    });
    spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    const fixture = TestBed.createComponent(QuoteListComponent);
    fixture.detectChanges();
    return fixture;
  }

  const cells = (fixture: ComponentFixture<QuoteListComponent>, column: string) =>
    Array.from<Element>(fixture.nativeElement.querySelectorAll(`td.mat-column-${column}`))
      .map(cell => (cell.textContent ?? '').replace(/\s+/g, ' ').trim());

  beforeEach(() => {
    service = jasmine.createSpyObj<QuoteService>('QuoteService',
      ['list', 'get', 'create', 'update', 'changeStatus', 'convert', 'downloadPdf']);
    service.list.and.returnValue(of(page([
      quote(1),
      quote(2, { status: 'CONVERTED', totalWithTax: 99.9, orderId: 5, orderNumber: 'ORD-2026-00005' })
    ])));
  });

  it('loads every quote, newest first, with its amount including tax', () => {
    const fixture = create();

    expect(service.list).toHaveBeenCalledWith({ q: '', status: '', customerId: null, page: 0, size: 10 });
    expect(cells(fixture, 'number')).toEqual(['DEV-2026-00001', 'DEV-2026-00002']);
    expect(cells(fixture, 'status')).toEqual(['Envoyé', 'Transformé en commande']);
    expect(cells(fixture, 'amount')[0]).toMatch(/^1\D190,000 TND$/);
    expect(cells(fixture, 'author')).toEqual(['employee@techdistrib.tn', 'employee@techdistrib.tn']);
  });

  it('calls them "Mes devis" for an employee, without the author column', () => {
    const fixture = create('EMPLOYEE');

    expect(fixture.nativeElement.textContent).toContain('Mes devis');
    expect(cells(fixture, 'author')).toEqual([]);
  });

  it('flags an open quote whose validity date is past', () => {
    service.list.and.returnValue(of(page([
      quote(1, { validUntil: '2020-01-31' }),
      quote(2, { validUntil: '2020-01-31', status: 'REJECTED' })
    ])));

    const validity = cells(create(), 'validUntil');

    expect(validity[0]).toContain('31/01/2020');
    expect(validity[0]).toContain('Dépassée');
    // A refused quote is closed: its date no longer matters.
    expect(validity[1]).not.toContain('Dépassée');
  });

  it('filters on the status given in the address', () => {
    create('MANAGER', { status: 'ACCEPTED' });

    expect(service.list).toHaveBeenCalledWith(jasmine.objectContaining({ status: 'ACCEPTED' }));
  });

  it('filters on the status chosen in the list', () => {
    const fixture = create();

    fixture.componentInstance.onStatusChange('DRAFT');

    expect(service.list).toHaveBeenCalledWith(jasmine.objectContaining({ status: 'DRAFT', page: 0 }));
    expect(fixture.componentInstance.statusFilterLabel('DRAFT')).toBe('Brouillon');
  });

  it('invites to make a first quote when there is none', () => {
    service.list.and.returnValue(of(page([])));

    expect(create().nativeElement.textContent).toContain('Aucun devis pour l\'instant.');
  });

  it('shows an error and lets the user try again', () => {
    service.list.and.returnValue(throwError(() => new HttpErrorResponse({ status: 500 })));
    const fixture = create();

    expect(fixture.componentInstance.errorMessage).toBeTruthy();

    service.list.and.returnValue(of(page([quote(1)])));
    fixture.componentInstance.reload();
    fixture.detectChanges();

    expect(cells(fixture, 'number')).toEqual(['DEV-2026-00001']);
  });
});
