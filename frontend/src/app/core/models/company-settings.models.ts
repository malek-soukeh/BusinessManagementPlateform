/** The seller printed on the invoices, quotes, credit notes, purchase orders, receipts and e-mails (D52). */
export interface CompanySettings {
  name: string | null;
  address: string | null;
  taxNumber: string | null;
  phone: string | null;
  email: string | null;
  bankAccount: string | null;
  /** Null while the settings were never saved. */
  updatedAt: string | null;
}

/** Body of PUT /company-settings: only the name is required, an empty value is left out of the documents. */
export interface CompanySettingsPayload {
  name: string;
  address: string | null;
  taxNumber: string | null;
  phone: string | null;
  email: string | null;
  bankAccount: string | null;
}
