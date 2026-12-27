/** One line of the « À faire » card (D55): only sent when there is something to do. */
export type TodoCode =
  | 'FAILED_DELIVERIES' | 'LOW_STOCK' | 'ORDERS_TO_CONFIRM' | 'LATE_PURCHASE_ORDERS' | 'CASH_TO_COLLECT'
  | 'UNPAID_INVOICES' | 'EXPIRING_QUOTES';

export interface TodoItem {
  code: TodoCode;
  count: number;
}
