import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../../environments/environment';
import { Reminder, ReminderHistory } from '../models/reminder.models';

/**
 * Payment reminders of an invoice. Every role reads them (an EMPLOYEE only for his orders);
 * only ADMIN and MANAGER send one by hand. The daily job sends the others.
 */
@Injectable({ providedIn: 'root' })
export class ReminderService {
  constructor(private readonly http: HttpClient) {}

  history(invoiceId: number): Observable<ReminderHistory> {
    return this.http.get<ReminderHistory>(this.url(invoiceId));
  }

  /** E-mails the next level to the customer, with the invoice PDF. A failure of the mail server comes back as FAILED. */
  send(invoiceId: number): Observable<Reminder> {
    return this.http.post<Reminder>(this.url(invoiceId), {});
  }

  private url(invoiceId: number): string {
    return `${environment.apiUrl}/invoices/${invoiceId}/reminders`;
  }
}
