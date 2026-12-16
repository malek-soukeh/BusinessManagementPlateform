import { DOCUMENT } from '@angular/common';
import { Component, LOCALE_ID, OnDestroy, OnInit, inject } from '@angular/core';
import { BehaviorSubject, Subscription, catchError, map, of, switchMap, tap } from 'rxjs';

import { CashForecast, ExpectedPayment, FORECAST_LENGTHS } from '../../core/models/cash-forecast.models';
import { ReportService } from '../../core/services/report.service';
import { extractErrorMessage } from '../../core/utils/http-error.util';
import { prefersReducedMotion } from '../../core/utils/motion.util';
import { ForecastChart, forecastChart } from './cash-forecast-chart';

type LoadResult = { forecast: CashForecast } | { error: string };

/** What the unpaid invoices should bring in, and when (ADMIN and MANAGER). */
@Component({
  selector: 'app-cash-forecast',
  templateUrl: './cash-forecast.component.html',
  styleUrls: ['./cash-forecast.component.scss']
})
export class CashForecastComponent implements OnInit, OnDestroy {
  private readonly reports = inject(ReportService);
  private readonly document = inject(DOCUMENT);
  private readonly locale = inject(LOCALE_ID);
  private readonly subscription = new Subscription();
  private readonly weeks$ = new BehaviorSubject<number>(13);

  readonly lengths = FORECAST_LENGTHS;
  readonly columns = ['expected', 'invoice', 'customer', 'due', 'amount'];
  readonly reducedMotion = prefersReducedMotion();

  forecast: CashForecast | null = null;
  chart: ForecastChart | null = null;
  loading = true;
  error: string | null = null;

  get weeks(): number {
    return this.weeks$.value;
  }

  ngOnInit(): void {
    this.subscription.add(
      this.weeks$.pipe(
        tap(() => {
          this.loading = true;
          this.error = null;
        }),
        switchMap(weeks => this.reports.cashForecast(weeks).pipe(
          map((forecast): LoadResult => ({ forecast })),
          catchError((error: unknown) =>
            of<LoadResult>({ error: extractErrorMessage(error, 'Impossible de calculer la prévision de trésorerie.') }))
        ))
      ).subscribe(result => {
        this.loading = false;
        if ('forecast' in result) {
          this.forecast = result.forecast;
          this.chart = this.buildChart(result.forecast);
        } else {
          this.error = result.error;
        }
      })
    );
  }

  ngOnDestroy(): void {
    this.subscription.unsubscribe();
  }

  setWeeks(weeks: number): void {
    if (weeks !== this.weeks) {
      this.weeks$.next(weeks);
    }
  }

  reload(): void {
    this.weeks$.next(this.weeks);
  }

  /** "habituellement +12 j" when the customer usually pays late. */
  delayLabel(payment: ExpectedPayment): string | null {
    return payment.customerDelayDays > 0 ? `paie en moyenne ${payment.customerDelayDays} j après l'échéance` : null;
  }

  private buildChart(forecast: CashForecast): ForecastChart {
    const styles = getComputedStyle(this.document.body);
    const color = (name: string, fallback: string) => styles.getPropertyValue(name).trim() || fallback;
    return forecastChart(forecast,
      { bar: color('--app-primary', '#2563eb'), current: color('--app-success', '#16a34a') },
      styles.color || '#475569', this.locale, !this.reducedMotion);
  }
}
