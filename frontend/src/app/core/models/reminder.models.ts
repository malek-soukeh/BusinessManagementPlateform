/** 1: polite reminder, 2: firmer reminder, 3: last reminder. */
export type ReminderLevel = 1 | 2 | 3;

export const REMINDER_LEVEL_LABELS: Record<ReminderLevel, string> = {
  1: 'Rappel courtois',
  2: 'Relance',
  3: 'Dernier rappel'
};

/** One payment reminder of an invoice. */
export interface Reminder {
  id: number;
  level: ReminderLevel;
  recipient: string;
  /** FAILED: the mail server refused or could not be reached; `error` says why. */
  status: 'SENT' | 'FAILED';
  error: string | null;
  /** Sent by the daily job (true) or by a user from the invoice. */
  automatic: boolean;
  sentBy: string | null;
  sentAt: string;
}

/** Response of GET /api/invoices/{id}/reminders. */
export interface ReminderHistory {
  /** A mail server is configured: reminders can leave. */
  emailEnabled: boolean;
  /** Issued or overdue invoice with something left to pay. */
  remindable: boolean;
  nextLevel: ReminderLevel;
  /** The e-mail of the customer. */
  recipient: string | null;
  /** Latest first. */
  reminders: Reminder[];
}
