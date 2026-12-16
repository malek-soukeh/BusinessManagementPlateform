import { registerLocaleData } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import localeFr from '@angular/common/locales/fr';
import { LOCALE_ID } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { RouterTestingModule } from '@angular/router/testing';
import { NgChartsModule } from 'ng2-charts';
import { of, throwError } from 'rxjs';

import { CashForecast } from '../../core/models/cash-forecast.models';
import { ReportService } from '../../core/services/report.service';
import { SharedModule } from '../../shared/shared.module';
import { forecastChart, shortDate } from './cash-forecast-chart';
import { CashForecastComponent } from './cash-forecast.component';

registerLocaleData(localeFr);

describe('CashForecastComponent', () => {
  const forecast = (changes: Partial<CashForecast> = {}): CashForecast => ({
    today: '2026-12-16', horizonEnd: '2027-01-10', weeks: 4,
    overdueAmount: 500, overdueCount: 1, thisWeekAmount: 600, next30DaysAmount: 2600, horizonAmount: 2600,
    laterAmount: 300, collectedThisMonth: 750,
    weekly: [
      { start: '2026-12-14', end: '2026-12-20', amount: 600, count: 1 },
      { start: '2026-12-21', end: '2026-12-27', amount: 0, count: 0 },
      { start: '2026-12-28', end: '2027-01-03', amount: 2000, count: 1 },
      { start: '2027-01-04', end: '2027-01-10', amount: 0, count: 0 }
    ],
    payments: [
      { invoiceId: 12, invoiceNumber: 'INV-2026-00012', customerId: 2, customerName: 'Client 2', remaining: 500,
        dueDate: '2026-11-26', expectedDate: '2026-12-08', customerDelayDays: 12, overdue: true },
      { invoiceId: 10, invoiceNumber: 'INV-2026-00010', customerId: 1, customerName: 'Client 1', remaining: 600,
        dueDate: '2026-12-18', expectedDate: '2026-12-18', customerDelayDays: 0, overdue: false }
    ],
    ...changes
  });

  let reports: jasmine.SpyObj<ReportService>;

  function create(): ComponentFixture<CashForecastComponent> {
    TestBed.configureTestingModule({
      declarations: [CashForecastComponent],
      imports: [SharedModule, NgChartsModule, NoopAnimationsModule, RouterTestingModule],
      providers: [{ provide: ReportService, useValue: reports }, { provide: LOCALE_ID, useValue: 'fr' }]
    });
    const fixture = TestBed.createComponent(CashForecastComponent);
    fixture.detectChanges();
    return fixture;
  }

  const text = (fixture: ComponentFixture<CashForecastComponent>) =>
    (fixture.nativeElement.textContent as string).replace(/\s+/g, ' ');

  beforeEach(() => {
    reports = jasmine.createSpyObj<ReportService>('ReportService', ['cashForecast']);
    reports.cashForecast.and.returnValue(of(forecast()));
  });

  it('shows the key figures over 3 months by default', () => {
    const fixture = create();
    const content = text(fixture);

    expect(reports.cashForecast).toHaveBeenCalledWith(13);
    expect(content).toContain('En retard');
    expect(content).toContain('500,000 TND');
    expect(content).toContain('Cette semaine');
    expect(content).toMatch(/2\D600,000 TND/);
    expect(content).toContain('puis 300,000 TND plus tard');
    expect(content).toContain('encaissé ce mois-ci : 750,000 TND');
    expect(fixture.nativeElement.querySelector('canvas')).not.toBeNull();
  });

  it('lists the invoices to collect, the late ones flagged, with the habit of the customer', () => {
    const fixture = create();
    const rows = Array.from<Element>(fixture.nativeElement.querySelectorAll('tr.mat-mdc-row'));

    expect(rows.length).toBe(2);
    expect(rows[0].classList).toContain('overdue-row');
    expect(rows[0].textContent).toContain('En retard');
    expect(rows[0].textContent).toContain('paie en moyenne 12 j après l\'échéance');
    expect(rows[1].textContent).not.toContain('paie en moyenne');
    expect((rows[1].querySelector('a') as HTMLAnchorElement).getAttribute('href')).toBe('/invoices/10');
  });

  it('changes the length of the forecast', () => {
    const fixture = create();

    fixture.componentInstance.setWeeks(26);
    fixture.componentInstance.setWeeks(26);

    expect(reports.cashForecast.calls.allArgs()).toEqual([[13], [26]]);
  });

  it('says when nothing is left to collect', () => {
    reports.cashForecast.and.returnValue(of(forecast({
      overdueAmount: 0, overdueCount: 0, thisWeekAmount: 0, next30DaysAmount: 0, horizonAmount: 0, laterAmount: 0,
      weekly: [], payments: []
    })));

    const content = text(create());

    expect(content).toContain('Aucun encaissement attendu');
    expect(content).toContain('tout est encaissé');
    expect(content).not.toContain('En retard');
  });

  it('shows the error and lets the user try again', () => {
    reports.cashForecast.and.returnValue(throwError(() => new HttpErrorResponse({ status: 500 })));
    const fixture = create();

    expect(fixture.componentInstance.error).toBeTruthy();

    reports.cashForecast.and.returnValue(of(forecast()));
    fixture.componentInstance.reload();

    expect(fixture.componentInstance.forecast).not.toBeNull();
  });

  it('draws one bar per week, the current one in its own color', () => {
    const chart = forecastChart(forecast(), { bar: 'blue', current: 'green' }, '#000', 'en-US', false);

    expect(chart.data.labels).toEqual(['14/12', '21/12', '28/12', '04/01']);
    expect(chart.data.datasets[0].data).toEqual([600, 0, 2000, 0]);
    expect(chart.data.datasets[0].backgroundColor).toEqual(['green', 'blue', 'blue', 'blue']);
    expect(chart.description).toContain('2,600.000 TND sur 4 semaines');
    expect(shortDate('2027-01-04')).toBe('04/01');
  });
});
