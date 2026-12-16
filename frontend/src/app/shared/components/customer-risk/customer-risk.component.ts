import { formatNumber } from '@angular/common';
import { Component, Input, LOCALE_ID, OnChanges, SimpleChanges, inject } from '@angular/core';
import { Subscription, catchError, of } from 'rxjs';

import {
  CustomerRisk, RISK_LEVEL_LABELS, RISK_LEVEL_TONES, needsAttention
} from '../../../core/models/customer.models';
import { CustomerService } from '../../../core/services/customer.service';

/**
 * Payment risk of a customer. As an alert (order and quote forms) it only shows up for a customer to
 * watch or at risk; detailed (customer form) it always shows the score and its reasons.
 */
@Component({
  selector: 'app-customer-risk',
  templateUrl: './customer-risk.component.html',
  styleUrls: ['./customer-risk.component.scss']
})
export class CustomerRiskComponent implements OnChanges {
  private readonly customers = inject(CustomerService);
  private readonly locale = inject(LOCALE_ID);
  private request: Subscription | null = null;

  @Input() customerId: number | null = null;
  /** Always shown, with every figure; otherwise only a warning when needed. */
  @Input() detailed = false;

  risk: CustomerRisk | null = null;

  get visible(): boolean {
    return this.risk !== null && (this.detailed || needsAttention(this.risk));
  }

  get label(): string {
    return this.risk ? RISK_LEVEL_LABELS[this.risk.level] : '';
  }

  get tone(): string {
    return this.risk ? `tone-${RISK_LEVEL_TONES[this.risk.level]}` : '';
  }

  /** The facts behind the score, in plain French. */
  get reasons(): string[] {
    const risk = this.risk;
    if (!risk) {
      return [];
    }
    if (risk.level === 'NEW') {
      return ['Aucune facture pour l\'instant : pas encore d\'historique de paiement.'];
    }
    const reasons: string[] = [];
    if (risk.overdueInvoices > 0) {
      reasons.push(`${risk.overdueInvoices} facture${risk.overdueInvoices > 1 ? 's' : ''} en retard, `
        + `jusqu'à ${this.days(risk.maxDaysLate)}${this.amount(risk.overdueAmount, ' (', ')')}.`);
    } else if (risk.openInvoices > 0) {
      reasons.push(`Aucune facture en retard (${risk.openInvoices} en cours${this.amount(risk.outstanding, ', ', '')}).`);
    } else {
      reasons.push('Aucune facture impayée.');
    }
    if (risk.onTimeRate !== null) {
      reasons.push(`${risk.onTimeRate} % des ${risk.paidInvoices} facture${risk.paidInvoices > 1 ? 's' : ''} payée`
        + `${risk.paidInvoices > 1 ? 's' : ''} à temps${risk.averageDaysLate
          ? `, retard moyen de ${this.days(risk.averageDaysLate)}` : ''}.`);
    }
    if (risk.creditExceeded) {
      reasons.push(risk.availableCredit !== null && risk.creditLimit !== null
        ? `Plafond de crédit dépassé de ${this.money(-risk.availableCredit)} TND `
          + `(plafond : ${this.money(risk.creditLimit)} TND).`
        : 'Plafond de crédit dépassé.');
    } else if (risk.creditLimit !== null && risk.availableCredit !== null) {
      reasons.push(`Crédit disponible : ${this.money(risk.availableCredit)} TND sur ${this.money(risk.creditLimit)} TND.`);
    }
    return reasons;
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['customerId']) {
      this.load();
    }
  }

  private load(): void {
    this.request?.unsubscribe();
    this.risk = null;
    if (this.customerId === null) {
      return;
    }
    // The risk is a help, never a blocker: an error simply shows nothing.
    this.request = this.customers.risk(this.customerId)
      .pipe(catchError(() => of(null)))
      .subscribe(risk => (this.risk = risk));
  }

  private days(days: number): string {
    return `${days} jour${days > 1 ? 's' : ''}`;
  }

  private money(value: number): string {
    return formatNumber(value, this.locale, '1.3-3');
  }

  private amount(value: number | null, before: string, after: string): string {
    return value === null ? '' : `${before}${this.money(value)} TND${after}`;
  }
}
