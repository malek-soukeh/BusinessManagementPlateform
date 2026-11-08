import { ORDER_STATUSES } from '../../core/models/order.models';
import { OrdersByStatus, SalesReport } from '../../core/models/report.models';
import { ChartPalette } from '../dashboard/dashboard-charts';
import { formatPeriod, ordersChart, salesChart } from './reports-charts';

describe('reports charts', () => {
  const palette: ChartPalette = {
    status: { PENDING: '#p', CONFIRMED: '#c', SHIPPED: '#s', DELIVERED: '#d', CANCELLED: '#x' },
    collected: '#collected',
    outstanding: '#outstanding',
    surface: '#fff'
  };

  describe('formatPeriod', () => {
    it('writes a day as dd/MM on the axis and dd/MM/yyyy in the tooltip', () => {
      expect(formatPeriod('2026-10-05', 'DAY', false)).toBe('05/10');
      expect(formatPeriod('2026-10-05', 'DAY', true)).toBe('05/10/2026');
    });

    it('writes a month with its year', () => {
      expect(formatPeriod('2026-10', 'MONTH', false)).toContain('oct');
      expect(formatPeriod('2026-10', 'MONTH', false)).toContain('2026');
      expect(formatPeriod('2026-10', 'MONTH', true)).toContain('octobre');
      expect(formatPeriod('2026-10', 'MONTH', true)).toContain('2026');
    });
  });

  describe('salesChart', () => {
    const report: SalesReport = {
      granularity: 'DAY',
      from: '2026-10-01',
      to: '2026-10-02',
      points: [
        { period: '2026-10-01', invoiceCount: 0, total: 0 },
        { period: '2026-10-02', invoiceCount: 2, total: 6189.19 }
      ],
      invoiceCount: 2,
      totalSales: 6189.19
    };

    it('draws one bar per point with the color of the theme', () => {
      const chart = salesChart(report, palette, '#000', 'en-US', false);

      expect(chart.data.labels).toEqual(['01/10', '02/10']);
      expect(chart.data.datasets[0].data).toEqual([0, 6189.19]);
      expect(chart.data.datasets[0].backgroundColor).toBe('#c');
    });

    it('describes the chart for a screen reader', () => {
      const chart = salesChart(report, palette, '#000', 'en-US', false);

      expect(chart.description).toContain('Ventes par jour');
      expect(chart.description).toContain('TND');
      expect(chart.description).toContain('2 facture(s)');
      expect(chart.description).toContain('01/10/2026');
      expect(chart.description).toContain('02/10/2026');
    });

    it('is animated only on request', () => {
      expect(salesChart(report, palette, '#000', 'en-US', false).options.animation).toBeFalse();
      expect(salesChart(report, palette, '#000', 'en-US', true).options.animation).toBeTruthy();
    });

    it('survives a period without point', () => {
      const chart = salesChart({ ...report, points: [], invoiceCount: 0, totalSales: 0 }, palette, '#000', 'en-US', false);

      expect(chart.data.labels).toEqual([]);
      expect(chart.description).toContain('—');
    });
  });

  describe('ordersChart', () => {
    const orders: OrdersByStatus = {
      counts: { PENDING: 1, CONFIRMED: 3, SHIPPED: 0, DELIVERED: 2, CANCELLED: 6 },
      total: 12
    };

    it('draws one horizontal bar per status, in the order of the statuses', () => {
      const chart = ordersChart(orders, palette, '#000', 'en-US', false);

      expect(chart.options.indexAxis).toBe('y');
      expect(chart.data.datasets[0].data).toEqual(ORDER_STATUSES.map(status => orders.counts[status]));
      expect(chart.data.datasets[0].backgroundColor).toEqual(ORDER_STATUSES.map(status => palette.status[status]));
    });

    it('counts a missing status as zero and gives the total', () => {
      const chart = ordersChart({ counts: { PENDING: 4 }, total: 4 }, palette, '#000', 'en-US', false);

      expect(chart.data.datasets[0].data.filter(value => value === 0).length).toBe(ORDER_STATUSES.length - 1);
      expect(chart.description).toContain('4 commande(s)');
    });
  });
});
