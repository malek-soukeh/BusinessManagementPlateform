-- Company settings (D52): the seller printed on the documents, edited from the screen.
-- One row only (id = 1). It is written at the first start from the COMPANY_* variables, then the
-- screen is the only source: the variables are no longer read.
CREATE TABLE company_settings (
    id           SMALLINT     NOT NULL,
    name         VARCHAR(150),
    address      VARCHAR(255),
    tax_number   VARCHAR(50),
    phone        VARCHAR(20),
    email        VARCHAR(255),
    bank_account VARCHAR(50),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT pk_company_settings PRIMARY KEY (id),
    CONSTRAINT ck_company_settings_single_row CHECK (id = 1)
);
