package com.businessmanagementplateform.backend.document;

/**
 * Where the documents, the receipts and the e-mails read the seller: the company settings of the
 * screen. Read at each use, so that a change shows on the next document without a restart.
 */
@FunctionalInterface
public interface CompanySource {

    CompanyProperties current();
}
