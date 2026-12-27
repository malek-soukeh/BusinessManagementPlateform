/** The VAT of a document at one rate (invoice, credit note, quote, sale). */
export interface VatLine {
  rate: number;
  /** Amount excluding tax at this rate, after its share of the discount. */
  taxable: number;
  taxAmount: number;
}

/** The rates of Tunisia, offered on a product: normal, intermediate, reduced, exempt. */
export const VAT_RATES = [19, 13, 7, 0];

/** Rate of a product the API did not send one for (before the VAT by product). */
export const DEFAULT_VAT_RATE = 19;

const hundredths = (rate: number) => Math.round(rate * 100);

/**
 * The VAT by rate, like the API (Vat.java): the amounts excluding tax are added up by rate, the discount of the
 * whole document is shared between the rates in proportion (the last rate, the lowest, takes the rounding), then
 * the VAT of each rate is rounded to the millime. Highest rate first. Amounts in millimes in, TND out.
 */
export function vatBreakdown(lines: { rate: number; millimes: number }[], discountMillimes = 0): VatLine[] {
  const byRate = new Map<number, number>();
  for (const line of lines) {
    const key = hundredths(line.rate);
    byRate.set(key, (byRate.get(key) ?? 0) + line.millimes);
  }
  const rates = [...byRate.keys()].sort((a, b) => b - a);
  const gross = rates.reduce((sum, rate) => sum + (byRate.get(rate) ?? 0), 0);
  let shared = 0;
  return rates.map((rate, index) => {
    const amount = byRate.get(rate) ?? 0;
    const share = index === rates.length - 1 ? discountMillimes - shared
      : gross === 0 ? 0 : Math.round(discountMillimes * amount / gross);
    shared += share;
    const taxable = amount - share;
    const tax = Math.round(taxable * rate / 10_000);
    return { rate: rate / 100, taxable: taxable / 1000, taxAmount: tax / 1000 };
  });
}

/** The VAT lines of a document, or one line from its single rate when the API sent no detail. */
export function vatLines(document: { taxes?: VatLine[]; taxRate: number | null; taxAmount: number }): VatLine[] {
  if (document.taxes?.length) {
    return document.taxes;
  }
  return [{ rate: document.taxRate ?? DEFAULT_VAT_RATE, taxable: 0, taxAmount: document.taxAmount }];
}
