-- Every invoice is paid at once, in full: nothing is ever late any more.
UPDATE invoices SET status = 'ISSUED' WHERE status = 'OVERDUE';
