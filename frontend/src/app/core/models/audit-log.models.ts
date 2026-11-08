/** One entry of the audit trail (GET /api/audit-logs). The trail is read-only. */
export interface AuditLog {
  id: number;
  userEmail: string;
  /** CREATE_ORDER, UPDATE_PRODUCT, DELETE_USER, LOGIN, LOGIN_FAILED, CHANGE_PASSWORD... */
  action: string;
  /** CUSTOMER, PRODUCT, ORDER... */
  entityType: string | null;
  entityId: number | null;
  /** Order number, invoice number, product reference, customer e-mail... when the response gave one. */
  entityLabel: string | null;
  httpMethod: string | null;
  path: string | null;
  details: string | null;
  /** ISO instant. */
  createdAt: string;
}

/** Filters and paging of the list; an empty string means "no filter". Dates are yyyy-MM-dd. */
export interface AuditLogQuery {
  q: string;
  action: string;
  entityType: string;
  from: string;
  to: string;
  page: number;
  size: number;
}
