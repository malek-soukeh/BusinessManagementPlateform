import { formatNumber } from '@angular/common';
import { ChartData, ChartOptions } from 'chart.js';

import { CashForecast } from '../../core/models/cash-forecast.models';

export interface ForecastChart {
  data: ChartData<'bar', number[], string>;
  options: ChartOptions<'bar'>;
  /** Text alternative of the canvas. */
  description: string;
}

const GRID_COLOR = 'rgba(148, 163, 184, 0.25)';

/** "14/12" from 2026-12-14. */
export function shortDate(iso: string): string {
  const [, month, day] = iso.split('-');
  return `${day}/${month}`;
}

/** One bar per week: what should come in, the current week highlighted. */
export function forecastChart(
  forecast: CashForecast, colors: { bar: string; current: string }, textColor: string, locale: string, animate: boolean
): ForecastChart {
  const money = (value: number) => `${formatNumber(value, locale, '1.3-3')} TND`;
  const labels = forecast.weekly.map(week => shortDate(week.start));

  return {
    data: {
      labels,
      datasets: [{
        data: forecast.weekly.map(week => week.amount),
        backgroundColor: forecast.weekly.map((_, i) => (i === 0 ? colors.current : colors.bar)),
        borderRadius: 4,
        maxBarThickness: 36
      }]
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      animation: animate ? { duration: 300 } : false,
      plugins: {
        legend: { display: false },
        tooltip: {
          callbacks: {
            title: items => {
              const week = forecast.weekly[items[0].dataIndex];
              return `Semaine du ${shortDate(week.start)} au ${shortDate(week.end)}`;
            },
            label: item => {
              const count = forecast.weekly[item.dataIndex].count;
              return ` ${money(item.parsed.y ?? 0)} · ${count} facture${count > 1 ? 's' : ''}`;
            }
          }
        }
      },
      scales: {
        x: { grid: { display: false }, ticks: { color: textColor, maxRotation: 0, autoSkip: true, maxTicksLimit: 13 } },
        y: {
          beginAtZero: true,
          grid: { color: GRID_COLOR },
          ticks: { color: textColor, callback: value => formatNumber(Number(value), locale, '1.0-0') }
        }
      }
    },
    description: `Encaissements attendus par semaine : ${money(forecast.horizonAmount)} sur ${forecast.weeks} semaines, `
      + `du ${shortDate(forecast.weekly[0]?.start ?? forecast.today)} au ${shortDate(forecast.horizonEnd)}.`
  };
}
