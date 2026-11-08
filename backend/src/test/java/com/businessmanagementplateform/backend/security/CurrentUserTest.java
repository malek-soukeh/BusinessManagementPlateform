package com.businessmanagementplateform.backend.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CurrentUserTest {

    private final CurrentUser currentUser = new CurrentUser();

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private void logInAs(String role) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                "user@techdistrib.tn", null, AuthorityUtils.createAuthorityList("ROLE_" + role)));
    }

    private void logInAnonymously() {
        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken(
                "key", "anonymous", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
    }

    @Test
    void administratorsAndManagersSeeTheCosts() {
        logInAs("ADMIN");
        assertThat(currentUser.canSeeCosts()).isTrue();

        logInAs("MANAGER");
        assertThat(currentUser.canSeeCosts()).isTrue();
    }

    @Test
    void employeesNeverSeeTheCosts() {
        logInAs("EMPLOYEE");

        assertThat(currentUser.canSeeCosts()).isFalse();
    }

    @Test
    void nobodySeesTheCostsWithoutAnAuthenticatedUser() {
        assertThat(currentUser.canSeeCosts()).isFalse();

        logInAnonymously();
        assertThat(currentUser.canSeeCosts()).isFalse();
    }

    @Test
    void administratorsAndManagersCanChangeTheStatusOfACustomer() {
        logInAs("ADMIN");
        assertThat(currentUser.canChangeCustomerStatus()).isTrue();

        logInAs("MANAGER");
        assertThat(currentUser.canChangeCustomerStatus()).isTrue();
    }

    @Test
    void employeesCannotChangeTheStatusOfACustomer() {
        logInAs("EMPLOYEE");

        assertThat(currentUser.canChangeCustomerStatus()).isFalse();
    }

    @Test
    void nobodyCanChangeTheStatusOfACustomerWithoutAnAuthenticatedUser() {
        assertThat(currentUser.canChangeCustomerStatus()).isFalse();

        logInAnonymously();
        assertThat(currentUser.canChangeCustomerStatus()).isFalse();
    }

    @Test
    void emailIsTheNameOfTheAuthenticatedUser() {
        logInAs("EMPLOYEE");

        assertThat(currentUser.email()).isEqualTo("user@techdistrib.tn");
    }

    @Test
    void emailIsNullWithoutAnAuthenticatedUser() {
        assertThat(currentUser.email()).isNull();

        logInAnonymously();
        assertThat(currentUser.email()).isNull();
    }

    @Test
    void administratorsAndManagersAreNotRestrictedToTheirOwnRecords() {
        logInAs("ADMIN");
        assertThat(currentUser.ownerFilter()).isNull();

        logInAs("MANAGER");
        assertThat(currentUser.ownerFilter()).isNull();
    }

    @Test
    void anEmployeeIsRestrictedToHisOwnRecords() {
        logInAs("EMPLOYEE");

        assertThat(currentUser.ownerFilter()).isEqualTo("user@techdistrib.tn");
    }

    @Test
    void theOwnerFilterNeverMeansEverythingWithoutAnAuthenticatedUser() {
        assertThatThrownBy(currentUser::ownerFilter).isInstanceOf(IllegalStateException.class);

        logInAnonymously();
        assertThatThrownBy(currentUser::ownerFilter).isInstanceOf(IllegalStateException.class);
    }
}
