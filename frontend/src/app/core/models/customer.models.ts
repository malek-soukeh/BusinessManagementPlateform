export type CustomerStatus = 'ACTIVE' | 'INACTIVE';

export interface Customer {
  id: number;
  firstName: string;
  lastName: string;
  /** Optional: without it, no reminder can be sent. */
  email: string | null;
  phone: string | null;
  address: string | null;
  company: string | null;
  taxNumber: string | null;
  status: CustomerStatus;
  /** The most the customer may owe at once (unpaid invoices); null: no limit. */
  creditLimit: number | null;
  createdAt: string;
  updatedAt: string;
}

/** Body of POST /api/customers. */
export interface CustomerPayload {
  firstName: string;
  lastName: string;
  email: string | null;
  phone: string | null;
  address: string | null;
  company: string | null;
  taxNumber: string | null;
  /** Only ADMIN and MANAGER may set or change it; the API refuses the others. */
  creditLimit: number | null;
}

/** Body of PUT /api/customers/{id}: the status is optional and left unchanged when absent. */
export interface CustomerUpdatePayload extends CustomerPayload {
  status?: CustomerStatus;
}

export interface CustomerQuery {
  q: string;
  /** Empty string means every status. */
  status: CustomerStatus | '';
  page: number;
  size: number;
}

export function customerToPayload(customer: Customer): CustomerPayload {
  return {
    firstName: customer.firstName,
    lastName: customer.lastName,
    email: customer.email,
    phone: customer.phone,
    address: customer.address,
    company: customer.company,
    taxNumber: customer.taxNumber,
    // Sent back as it is: a PUT without it would remove the limit.
    creditLimit: customer.creditLimit
  };
}

/** NEW: no invoice yet; GOOD: reliable; WATCH: to watch; RISKY: at risk. */
export type RiskLevel = 'NEW' | 'GOOD' | 'WATCH' | 'RISKY';

export const RISK_LEVEL_LABELS: Record<RiskLevel, string> = {
  NEW: 'Nouveau client',
  GOOD: 'Fiable',
  WATCH: 'À surveiller',
  RISKY: 'À risque'
};

export const RISK_LEVEL_TONES: Record<RiskLevel, string> = {
  NEW: 'muted',
  GOOD: 'success',
  WATCH: 'warning',
  RISKY: 'danger'
};

/**
 * Payment risk of a customer (GET /api/customers/{id}/risk). Score from 0 to 100: current delays,
 * punctuality of the past payments, credit limit. The amounts are null for an EMPLOYEE.
 */
export interface CustomerRisk {
  customerId: number;
  level: RiskLevel;
  /** Null for a new customer. */
  score: number | null;
  openInvoices: number;
  outstanding: number | null;
  overdueInvoices: number;
  overdueAmount: number | null;
  /** Longest current delay, in days. */
  maxDaysLate: number;
  paidInvoices: number;
  /** Share of the invoices paid on time, in percent; null without history. */
  onTimeRate: number | null;
  averageDaysLate: number | null;
  creditLimit: number | null;
  /** Limit minus what is owed; negative when the limit is exceeded. */
  availableCredit: number | null;
  creditExceeded: boolean;
}

/** A customer worth a warning before selling to him again. */
export function needsAttention(risk: CustomerRisk): boolean {
  return risk.level === 'WATCH' || risk.level === 'RISKY' || risk.creditExceeded;
}