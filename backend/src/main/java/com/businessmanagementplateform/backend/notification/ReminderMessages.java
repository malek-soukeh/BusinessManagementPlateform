package com.businessmanagementplateform.backend.notification;

import com.businessmanagementplateform.backend.document.CompanyProperties;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.entity.Invoice;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** The French texts of the three levels of payment reminder. */
public final class ReminderMessages {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private ReminderMessages() {
    }

    /** Subject and body of a reminder. */
    public record Message(String subject, String text) {
    }

    /**
     * @param remaining what is left to pay
     * @param daysLate  whole days since the due date
     */
    public static Message build(int level, Invoice invoice, BigDecimal remaining, long daysLate,
                                CompanyProperties company) {
        String number = invoice.getInvoiceNumber();
        String facts = "la facture " + number + " du " + DATE.format(invoice.getIssueDate())
                + ", d'un montant restant dû de " + dinars(remaining) + ", payable au " + DATE.format(invoice.getDueDate());

        String subject;
        String body;
        switch (level) {
            case 1 -> {
                subject = "Rappel : facture " + number + " arrivée à échéance";
                body = "Sauf erreur de notre part, " + facts + ", n'a pas encore été réglée.\n\n"
                        + "Il s'agit peut-être d'un simple oubli : nous vous remercions de bien vouloir procéder "
                        + "à son règlement dans les meilleurs délais.";
            }
            case 2 -> {
                subject = "Relance : facture " + number + " impayée";
                body = "Malgré notre précédent rappel, " + facts + ", reste impayée à ce jour, avec "
                        + days(daysLate) + " de retard.\n\n"
                        + "Nous vous prions de bien vouloir régulariser cette situation rapidement, ou de nous "
                        + "contacter si vous rencontrez une difficulté.";
            }
            default -> {
                subject = "Dernier rappel : facture " + number + " impayée";
                body = "Malgré nos relances, " + facts + ", reste impayée, avec " + days(daysLate) + " de retard.\n\n"
                        + "Sans règlement de votre part sous 8 jours, nous serons contraints d'envisager d'autres "
                        + "démarches pour le recouvrement de cette somme.";
            }
        }

        StringBuilder text = new StringBuilder()
                .append("Bonjour ").append(greeting(invoice.getOrder().getCustomer())).append(",\n\n")
                .append(body).append("\n\n")
                .append("Vous trouverez la facture en pièce jointe.");
        if (!blank(company.bankAccount())) {
            text.append(" Règlement possible par virement : RIB ").append(company.bankAccount()).append('.');
        }
        text.append("\n\nSi vous avez déjà effectué ce paiement, merci de ne pas tenir compte de ce message.\n\n")
                .append("Cordialement,\n");
        text.append(blank(company.name()) ? "Le service comptabilité" : company.name());
        if (!blank(company.phone())) {
            text.append("\nTél. : ").append(company.phone());
        }
        if (!blank(company.email())) {
            text.append('\n').append(company.email());
        }
        return new Message(subject, text.toString());
    }

    private static String greeting(Customer customer) {
        return customer.getFirstName() + " " + customer.getLastName();
    }

    private static String days(long days) {
        return days + (days > 1 ? " jours" : " jour");
    }

    /** 1234.5 gives "1 234,500 DT". */
    static String dinars(BigDecimal amount) {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.FRANCE);
        symbols.setGroupingSeparator(' ');
        symbols.setDecimalSeparator(',');
        return new DecimalFormat("#,##0.000", symbols).format(amount.setScale(3, RoundingMode.HALF_UP)) + " DT";
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
