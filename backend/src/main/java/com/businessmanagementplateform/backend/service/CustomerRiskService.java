package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.dto.CustomerRiskResponse;
import com.businessmanagementplateform.backend.entity.Customer;
import com.businessmanagementplateform.backend.enums.InvoiceStatus;
import com.businessmanagementplateform.backend.exception.InvalidRequestException;
import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.exception.ResourceNotFoundException;
import com.businessmanagementplateform.backend.repository.CustomerRepository;
import com.businessmanagementplateform.backend.repository.InvoicePaidAmount;
import com.businessmanagementplateform.backend.repository.InvoiceRepository;
import com.businessmanagementplateform.backend.repository.OpenInvoiceRow;
import com.businessmanagementplateform.backend.repository.PaidInvoiceRow;
import com.businessmanagementplateform.backend.repository.PaymentRepository;
import com.businessmanagementplateform.backend.security.CurrentUser;
import com.businessmanagementplateform.backend.service.CustomerRiskCalculator.OpenInvoice;
import com.businessmanagementplateform.backend.service.CustomerRiskCalculator.PaidInvoice;
import com.businessmanagementplateform.backend.service.CustomerRiskCalculator.Risk;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Payment risk of customers (CustomerRiskCalculator), read for a whole page of customers in three
 * queries. Every role sees the level and the score; only ADMIN and MANAGER see the amounts.
 */
@Service
@RequiredArgsConstructor
public class CustomerRiskService {

    /** A page of the customer list asks for at most this many customers at once. */
    static final int MAX_CUSTOMERS = 100;

    private static final List<InvoiceStatus> OPEN = List.of(InvoiceStatus.ISSUED, InvoiceStatus.OVERDUE);

    private final CustomerRepository customerRepository;
    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final CurrentUser currentUser;
    private final Clock clock;

    @Transactional(readOnly = true)
    public CustomerRiskResponse risk(Long customerId) {
        if (!customerRepository.existsById(customerId)) {
            throw new ResourceNotFoundException("Customer not found with id " + customerId);
        }
        return risks(List.of(customerId)).get(0);
    }

    /** The risk of each customer, in the order asked; an unknown id is left out. */
    @Transactional(readOnly = true)
    public List<CustomerRiskResponse> risks(Collection<Long> customerIds) {
        Set<Long> ids = new LinkedHashSet<>(customerIds);
        if (ids.isEmpty()) {
            return List.of();
        }
        if (ids.size() > MAX_CUSTOMERS) {
            throw new InvalidRequestException(ErrorCode.INVALID_PARAMETER,
                    "Invalid value for parameter 'ids': at most " + MAX_CUSTOMERS + " customers at once");
        }

        Map<Long, Customer> customers = new HashMap<>();
        customerRepository.findAllById(ids).forEach(customer -> customers.put(customer.getId(), customer));

        List<OpenInvoiceRow> openRows = invoiceRepository.findByCustomers(OPEN, ids);
        Map<Long, BigDecimal> paid = new HashMap<>();
        if (!openRows.isEmpty()) {
            for (InvoicePaidAmount row : paymentRepository.sumAmountByInvoiceIds(
                    openRows.stream().map(OpenInvoiceRow::getInvoiceId).toList())) {
                paid.put(row.getInvoiceId(), row.getPaidAmount());
            }
        }
        Map<Long, List<OpenInvoice>> openByCustomer = new HashMap<>();
        for (OpenInvoiceRow row : openRows) {
            BigDecimal remaining = row.getTotalAmount()
                    .subtract(paid.getOrDefault(row.getInvoiceId(), BigDecimal.ZERO)).max(BigDecimal.ZERO);
            openByCustomer.computeIfAbsent(row.getCustomerId(), id -> new ArrayList<>())
                    .add(new OpenInvoice(remaining, row.getDueDate()));
        }

        Map<Long, List<PaidInvoice>> paidByCustomer = new HashMap<>();
        for (PaidInvoiceRow row : paymentRepository.findPaidInvoicesByCustomers(ids)) {
            paidByCustomer.computeIfAbsent(row.getCustomerId(), id -> new ArrayList<>())
                    .add(new PaidInvoice(row.getDueDate(), LocalDate.ofInstant(row.getPaidAt(), clock.getZone())));
        }

        LocalDate today = LocalDate.now(clock);
        boolean showAmounts = currentUser.canSeeCosts();
        List<CustomerRiskResponse> result = new ArrayList<>();
        for (Long id : ids) {
            Customer customer = customers.get(id);
            if (customer == null) {
                continue;
            }
            Risk risk = CustomerRiskCalculator.compute(openByCustomer.getOrDefault(id, List.of()),
                    paidByCustomer.getOrDefault(id, List.of()), customer.getCreditLimit(), today);
            result.add(toResponse(id, risk, showAmounts));
        }
        return result;
    }

    private static CustomerRiskResponse toResponse(Long customerId, Risk risk, boolean showAmounts) {
        return new CustomerRiskResponse(
                customerId,
                risk.level().name(),
                risk.score(),
                risk.openInvoices(),
                showAmounts ? risk.outstanding() : null,
                risk.overdueInvoices(),
                showAmounts ? risk.overdueAmount() : null,
                risk.maxDaysLate(),
                risk.paidInvoices(),
                risk.onTimeRate(),
                risk.averageDaysLate(),
                showAmounts ? risk.creditLimit() : null,
                showAmounts ? risk.availableCredit() : null,
                risk.creditExceeded());
    }
}
