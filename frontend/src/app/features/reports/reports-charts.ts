import { formatNumber } from '@angular/common';
import { ChartData, ChartOptions } from 'chart.js';

import { ORDER_STATUSES, ORDER_STATUS_LABELS } from '../../core/models/order.models';
import { OrdersByStatus, SalesGranularity, SalesReport } from '../../core/models/report.models';
import { ChartPalette } from '../dashboard/dashboard-charts';

export interface BarChart {
  data: ChartData<'bar', number[], string>;
  options: ChartOptions<'bar'>;
  /** Text alternative of the canvas. */
  description: string;
}

const GRID_COLOR = 'rgba(148, 163, 184, 0.25)';

/**
 * "05/10" or "oct. 2026" on the axis; with `full` the whole date for the tooltip ("05/10/2026", "octobre 2026").
 * The period is yyyy-MM-dd for a day and yyyy-MM for a month.
 */
export function formatPeriod(period: string, granularity: SalesGranularity, full: boolean): string {
  const [year, month, day] = period.split('-').map(Number);
  if (granularity === 'MONTH') {
    return new Date(year, month - 1, 1).toLocaleDateString('fr-FR', { month: full ? 'long' : 'short', year: 'numeric' });
  }
  const dd = String(day).padStart(2, '0');
  const mm = String(month).padStart(2, '0');
  return full ? `${dd}/${mm}/${year}` : `${dd}/${mm}`;
}

/** Sales of the period: one bar per day or per month. */
export function salesChart(
  report: SalesReport, palette: ChartPalette, textColor: string, locale: string, animate: boolean
): BarChart {
  const labels = report.points.map(point => formatPeriod(point.period, report.granularity, false));
  const titles = report.points.map(point => formatPeriod(point.period, report.granularity, true));
  const money = (value: number) => `${formatNumber(value, locale, '1.3-3')} TND`;
  const unit = report.granularity === 'DAY' ? 'jour' : 'mois';

  return {
    data: {
      labels,
      datasets: [{
        data: report.points.map(point => point.total),
        backgroundColor: palette.status.CONFIRMED,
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
            title: items => titles[items[0].dataIndex],
            label: item => {
              const count = report.points[item.dataIndex].invoiceCount;
              return ` ${money(item.parsed.y ?? 0)} · ${count} facture${count > 1 ? 's' : ''}`;
            }
          }
        }
      },
      scales: {
        x: { grid: { display: false }, ticks: { color: textColor, maxRotation: 0, autoSkip: true, maxTicksLimit: 12 } },
        y: {
          beginAtZero: true,
          grid: { color: GRID_COLOR },
          ticks: { color: textColor, callback: value => formatNumber(Number(value), locale, '1.0-0') }
        }
      }
    },
    description: `Ventes par ${unit} : ${money(report.totalSales)} sur ${report.invoiceCount} facture(s), `
      + `du ${titles[0] ?? '—'} au ${titles[titles.length - 1] ?? '—'}.`
  };
}

/** Orders per status, horizontal bars colored like the status chips of the dashboard. */
export function ordersChart(
  orders: OrdersByStatus, palette: ChartPalette, textColor: string, locale: string, animate: boolean
): BarChart {
  const values = ORDER_STATUSES.map(status => orders.counts[status] ?? 0);
  const labels = ORDER_STATUSES.map(status => ORDER_STATUS_LABELS[status]);
  const details = labels.map((label, i) => `${label} : ${formatNumber(values[i], locale, '1.0-0')}`).join(', ');

  return {
    data: {
      labels,
      datasets: [{
        data: values,
        backgroundColor: ORDER_STATUSES.map(status => palette.status[status]),
        borderRadius: 4,
        maxBarThickness: 28
      }]
    },
    options: {
      indexAxis: 'y',
      responsive: true,
      maintainAspectRatio: false,
      animation: animate ? { duration: 300 } : false,
      plugins: {
        legend: { display: false },
        tooltip: { callbacks: { label: item => ` ${formatNumber(item.parsed.x ?? 0, locale, '1.0-0')} commande(s)` } }
      },
      scales: {
        x: { beginAtZero: true, grid: { color: GRID_COLOR }, ticks: { precision: 0, color: textColor } },
        y: { grid: { display: false }, ticks: { color: textColor } }
      }
    },
    description: `Répartition de ${formatNumber(orders.total, locale, '1.0-0')} commande(s) par statut. ${details}.`
  };
}
