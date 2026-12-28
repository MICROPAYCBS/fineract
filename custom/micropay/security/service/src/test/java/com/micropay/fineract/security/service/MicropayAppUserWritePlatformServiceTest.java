/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.security.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.PersistenceException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.apache.fineract.commands.domain.CommandSource;
import org.apache.fineract.commands.domain.CommandSourceRepository;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.PlatformEmailSendException;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformPasswordEncoder;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
import org.apache.fineract.organisation.staff.domain.Staff;
import org.apache.fineract.organisation.staff.domain.StaffRepository;
import org.apache.fineract.organisation.staff.exception.StaffNotFoundException;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.AppUserPreviousPassword;
import org.apache.fineract.useradministration.domain.AppUserPreviousPasswordRepository;
import org.apache.fineract.useradministration.domain.AppUserRepository;
import org.apache.fineract.useradministration.domain.Permission;
import org.apache.fineract.useradministration.domain.Role;
import org.apache.fineract.useradministration.domain.RoleRepository;
import org.apache.fineract.useradministration.domain.UserDomainService;
import org.apache.fineract.useradministration.exception.PasswordMustBeDifferentException;
import org.apache.fineract.useradministration.exception.PasswordPreviouslyUsedException;
import org.apache.fineract.useradministration.exception.RoleNotFoundException;
import org.apache.fineract.useradministration.exception.UserNotFoundException;
import org.apache.fineract.useradministration.service.UserDataValidator;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.orm.jpa.JpaSystemException;
import org.springframework.security.core.userdetails.User;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class MicropayAppUserWritePlatformServiceTest {

    private static final long ADMIN_ID = 1L;
    private static final long USER_ID = 20L;
    private static final long OFFICE_ID = 2L;
    private static final long STAFF_ID = 7L;
    private static final long TELLER_ROLE = 3L;
    private static final long MANAGER_ROLE = 4L;
    private static final String OLD_HASH = "hash-of-old";
    private static final String NEW_HASH = "hash-of-new";

    private final FromJsonHelper json = new FromJsonHelper();

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private UserDomainService userDomainService;
    @Mock
    private PlatformPasswordEncoder passwordEncoder;
    @Mock
    private AppUserRepository users;
    @Mock
    private OfficeRepositoryWrapper offices;
    @Mock
    private RoleRepository roles;
    @Mock
    private UserDataValidator validator;
    @Mock
    private AppUserPreviousPasswordRepository previousPasswords;
    @Mock
    private StaffRepository staffRepository;
    @Mock
    private ConfigurationDomainService configuration;
    @Mock
    private CommandSourceRepository commandSources;

    @InjectMocks
    private MicropayAppUserWritePlatformServiceJpaRepositoryImpl service;

    private Office office;
    private Role tellerRole;
    private Role managerRole;
    private AppUser admin;
    private AppUser user;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Africa/Kampala", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 1, 15))));
        this.office = office(OFFICE_ID, ".2.");
        this.tellerRole = role(TELLER_ROLE, "READ_CLIENT");
        this.managerRole = role(MANAGER_ROLE, "UPDATE_USER");
        this.admin = user(ADMIN_ID, "admin", role(1L, "ALL_FUNCTIONS"));
        this.user = user(USER_ID, "jane", this.tellerRole);
        signIn(this.admin);
        lenient().when(this.users.findById(USER_ID)).thenReturn(Optional.of(this.user));
        lenient().when(this.passwordEncoder.matches("old", OLD_HASH)).thenReturn(true);
        lenient().when(this.passwordEncoder.encode(any())).thenReturn(NEW_HASH);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    // create

    @Test
    void aNewUserGetsTheOfficeRolesStaffAndOptionsSent() {
        final Staff staff = staffInOffice(OFFICE_ID);
        when(this.offices.findOneWithNotFoundDetection(OFFICE_ID)).thenReturn(this.office);

        this.service.createUser(command("""
                {"username":"paul","password":"Secret1!","firstname":"Paul","lastname":"Okello","email":"paul@example.org",
                 "officeId":2,"staffId":7,"roles":["3","4"],"sendPasswordToEmail":false,"passwordNeverExpires":true,
                 "isLoginRetriesEnabled":true,"isPasswordResetAllowed":true}"""));

        final AppUser created = createdUser(false);
        assertThat(created.getUsername()).isEqualTo("paul");
        assertThat(created.getPassword()).isEqualTo("Secret1!");
        assertThat(created.getEmail()).isEqualTo("paul@example.org");
        assertThat(created.getOffice()).isSameAs(this.office);
        assertThat(created.getStaff()).isSameAs(staff);
        assertThat(created.getRoles()).containsExactlyInAnyOrder(this.tellerRole, this.managerRole);
        assertThat(created.getPasswordNeverExpires()).isTrue();
        assertThat(created.isLoginRetryLimitEnabled()).isTrue();
        assertThat(created.isPasswordResetAllowed()).isTrue();
        assertThat(created.isPasswordResetRequired()).isFalse();
        assertThat(created.isEnabled()).isTrue();
    }

    @Test
    void theOptionsAreOffForANewUserUnlessSent() {
        when(this.offices.findOneWithNotFoundDetection(OFFICE_ID)).thenReturn(this.office);

        this.service.createUser(newUser("false"));

        final AppUser created = createdUser(false);
        assertThat(created.getStaff()).isNull();
        assertThat(created.getPasswordNeverExpires()).isFalse();
        assertThat(created.isLoginRetryLimitEnabled()).isFalse();
        assertThat(created.isPasswordResetAllowed()).isFalse();
    }

    @Test
    void aPasswordSentByEmailIsGeneratedAndNotTheOneInTheRequest() {
        when(this.offices.findOneWithNotFoundDetection(OFFICE_ID)).thenReturn(this.office);

        this.service.createUser(newUser("true"));

        assertThat(createdUser(true).getPassword()).hasSize(13).isNotEqualTo("Secret1!");
    }

    @Test
    void aNewUserMustChangeThePasswordWhenTheSettingIsOn() {
        when(this.offices.findOneWithNotFoundDetection(OFFICE_ID)).thenReturn(this.office);
        when(this.configuration.isForcePasswordResetOnFirstLoginEnabled()).thenReturn(true);

        this.service.createUser(newUser("false"));

        assertThat(createdUser(false).isPasswordResetRequired()).isTrue();
    }

    @Test
    void aNewUserIsRefusedWhenTheStaffMemberIsNotInTheOffice() {
        when(this.offices.findOneWithNotFoundDetection(OFFICE_ID)).thenReturn(this.office);
        when(this.staffRepository.findByOffice(STAFF_ID, OFFICE_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> this.service.createUser(command("{\"officeId\":2,\"staffId\":7,\"roles\":[\"3\"]}")))
                .isInstanceOf(StaffNotFoundException.class);
        verifyNoInteractions(this.userDomainService);
    }

    @Test
    void aNewUserIsRefusedWhenARoleDoesNotExist() {
        when(this.offices.findOneWithNotFoundDetection(OFFICE_ID)).thenReturn(this.office);
        when(this.roles.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> this.service.createUser(command("{\"officeId\":2,\"roles\":[\"99\"]}")))
                .isInstanceOf(RoleNotFoundException.class);
        verifyNoInteractions(this.userDomainService);
    }

    @Test
    void nothingIsCreatedWhenTheRequestIsInvalid() {
        doThrow(new PlatformApiDataValidationException(List.of())).when(this.validator).validateForCreate(any());

        assertThatThrownBy(() -> this.service.createUser(newUser("false"))).isInstanceOf(PlatformApiDataValidationException.class);
        verifyNoInteractions(this.userDomainService);
    }

    @Test
    void aUsernameAlreadyInUseIsNamedInTheError() {
        when(this.offices.findOneWithNotFoundDetection(OFFICE_ID)).thenReturn(this.office);
        doThrow(new DataIntegrityViolationException("insert", new RuntimeException("violates constraint \"username_org\"")))
                .when(this.userDomainService).create(any(), any());

        assertThatThrownBy(() -> this.service.createUser(newUser("false"))).isInstanceOfSatisfying(PlatformDataIntegrityException.class,
                e -> {
                    assertThat(e.getGlobalisationMessageCode()).isEqualTo("error.msg.user.duplicate.username");
                    assertThat(e.getDefaultUserMessage()).contains("paul");
                });
    }

    // update

    @Test
    void anUpdateAppliesAndReportsOnlyWhatChanged() {
        final CommandProcessingResult result = this.service.updateUser(USER_ID, command("""
                {"username":"jane2","firstname":"Janet","lastname":"Tester","email":"janet@example.org","passwordNeverExpires":true,
                 "isLoginRetriesEnabled":true,"isPasswordResetAllowed":true}"""));

        assertThat(result.getChanges()).containsOnlyKeys("username", "firstname", "email", "passwordNeverExpires", "isLoginRetriesEnabled",
                "isPasswordResetAllowed");
        assertThat(this.user.getUsername()).isEqualTo("jane2");
        assertThat(this.user.getFirstname()).isEqualTo("Janet");
        assertThat(this.user.getEmail()).isEqualTo("janet@example.org");
        assertThat(this.user.getPasswordNeverExpires()).isTrue();
        assertThat(this.user.isLoginRetryLimitEnabled()).isTrue();
        assertThat(this.user.isPasswordResetAllowed()).isTrue();
        verify(this.users).saveAndFlush(this.user);
        verifyNoInteractions(this.previousPasswords);
    }

    @Test
    void anUpdateThatChangesNothingIsNotSaved() {
        final CommandProcessingResult result = this.service.updateUser(USER_ID,
                command("{\"username\":\"jane\",\"password\":\"old\",\"officeId\":2,\"roles\":[\"3\"],\"isLoginRetriesEnabled\":false}"));

        assertThat(result.getChanges()).isNullOrEmpty();
        assertThat(this.user.getPassword()).isEqualTo(OLD_HASH);
        verify(this.users, never()).saveAndFlush(any());
    }

    /** Sending the option unchanged must not quietly unlock a locked user. */
    @Test
    void aLockedUserStaysLockedWhenLoginRetriesIsSentUnchanged() {
        lockUser();

        this.service.updateUser(USER_ID, command("{\"isLoginRetriesEnabled\":true}"));

        assertThat(this.user.isAccountNonLocked()).isFalse();
    }

    @Test
    void turningLoginRetriesOffUnlocksTheUser() {
        lockUser();

        this.service.updateUser(USER_ID, command("{\"isLoginRetriesEnabled\":false}"));

        assertThat(this.user.isAccountNonLocked()).isTrue();
    }

    @Test
    void anAdministratorCanChangeAnotherUsersRoles() {
        this.service.updateUser(USER_ID, command("{\"roles\":[\"4\"]}"));

        assertThat(this.user.getRoles()).containsExactly(this.managerRole);
    }

    @Test
    void usersCannotChangeTheirOwnRoles() {
        signIn(this.user);

        assertThatThrownBy(() -> this.service.updateUser(USER_ID, command("{\"roles\":[\"3\",\"4\"]}")))
                .isInstanceOf(NoAuthorizationException.class);
        assertThat(this.user.getRoles()).containsExactly(this.tellerRole);
        verify(this.users, never()).saveAndFlush(any());
    }

    @Test
    void usersCannotChangeTheirOwnOffice() {
        signIn(this.user);

        assertThatThrownBy(() -> this.service.updateUser(USER_ID, command("{\"officeId\":5}")))
                .isInstanceOf(NoAuthorizationException.class);
        assertThat(this.user.getOffice()).isSameAs(this.office);
        verify(this.users, never()).saveAndFlush(any());
    }

    @Test
    void aUserWithAllFunctionsMayChangeTheirOwnRoles() {
        when(this.users.findById(ADMIN_ID)).thenReturn(Optional.of(this.admin));

        this.service.updateUser(ADMIN_ID, command("{\"roles\":[\"4\"]}"));

        assertThat(this.admin.getRoles()).containsExactly(this.managerRole);
    }

    @Test
    void aStaffMemberIsLookedUpInTheNewOfficeWhenBothChange() {
        final Office newOffice = office(5L, ".2.5.");
        when(this.offices.findOneWithNotFoundDetection(5L)).thenReturn(newOffice);
        final Staff staff = staffInOffice(5L);

        this.service.updateUser(USER_ID, command("{\"officeId\":5,\"staffId\":7}"));

        assertThat(this.user.getOffice()).isSameAs(newOffice);
        assertThat(this.user.getStaff()).isSameAs(staff);
    }

    @Test
    void theStaffMemberCanBeRemoved() {
        this.user.changeStaff(staff());

        this.service.updateUser(USER_ID, command("{\"staffId\":null}"));

        assertThat(this.user.getStaff()).isNull();
        verify(this.users).saveAndFlush(this.user);
    }

    @Test
    void theOfficeCannotChangeWhileTheStaffMemberBelongsToTheOldOne() {
        this.user.changeStaff(staff());
        final Office newOffice = office(5L, ".2.5.");
        when(this.offices.findOneWithNotFoundDetection(5L)).thenReturn(newOffice);
        when(this.staffRepository.findByOffice(STAFF_ID, 5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> this.service.updateUser(USER_ID, command("{\"officeId\":5}"))).isInstanceOf(StaffNotFoundException.class);
        verify(this.users, never()).saveAndFlush(any());
    }

    @Test
    void aPasswordSetByAnAdministratorMustBeChangedAtLoginWhenTheSettingIsOn() {
        when(this.configuration.isForcePasswordResetOnFirstLoginEnabled()).thenReturn(true);

        final CommandProcessingResult result = this.service.updateUser(USER_ID, command("{\"password\":\"new\"}"));

        assertThat(this.user.getPassword()).isEqualTo(NEW_HASH);
        assertThat(this.user.isPasswordResetRequired()).isTrue();
        assertThat(result.getChanges()).containsExactly(Map.entry("password", true));
        assertThat(savedHistoryPassword()).isEqualTo(OLD_HASH);
    }

    @Test
    void usersWhoSetTheirOwnPasswordNeedNotChangeItAgain() {
        signIn(this.user);
        lenient().when(this.configuration.isForcePasswordResetOnFirstLoginEnabled()).thenReturn(true);

        this.service.updateUser(USER_ID, command("{\"password\":\"new\"}"));

        assertThat(this.user.getPassword()).isEqualTo(NEW_HASH);
        assertThat(this.user.isPasswordResetRequired()).isFalse();
    }

    @Test
    void theSystemUserCannotBeRenamed() {
        final AppUser system = user(USER_ID, "system", this.tellerRole);
        when(this.users.findById(USER_ID)).thenReturn(Optional.of(system));

        assertThatThrownBy(() -> this.service.updateUser(USER_ID, command("{\"username\":\"other\"}")))
                .isInstanceOf(NoAuthorizationException.class);
        verify(this.users, never()).saveAndFlush(any());
    }

    @Test
    void anUpdateToAUsernameInUseIsNamedInTheError() {
        when(this.users.saveAndFlush(this.user)).thenThrow(
                new JpaSystemException(new RuntimeException("flush", new RuntimeException("violates constraint \"username_org\""))));

        assertThatThrownBy(() -> this.service.updateUser(USER_ID, command("{\"username\":\"paul\"}"))).isInstanceOfSatisfying(
                PlatformDataIntegrityException.class,
                e -> assertThat(e.getGlobalisationMessageCode()).isEqualTo("error.msg.user.duplicate.username"));
    }

    @Test
    void anUnknownUserCannotBeUpdated() {
        when(this.users.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> this.service.updateUser(99L, command("{\"firstname\":\"X\"}"))).isInstanceOf(UserNotFoundException.class);
    }

    // change password

    @Test
    void aChangedPasswordIsSavedWithTheOldOneInTheHistory() {
        this.user.updatePasswordResetRequired(true);

        final CommandProcessingResult result = this.service.changeUserPassword(USER_ID, command("{\"password\":\"new\"}"));

        assertThat(this.user.getPassword()).isEqualTo(NEW_HASH);
        assertThat(this.user.isPasswordResetRequired()).isFalse();
        assertThat(result.getChanges()).containsExactly(Map.entry("password", true));
        verify(this.users).saveAndFlush(this.user);
        assertThat(savedHistoryPassword()).isEqualTo(OLD_HASH);
    }

    @Test
    void theCurrentPasswordCannotBeSetAgain() {
        assertThatThrownBy(() -> this.service.changeUserPassword(USER_ID, command("{\"password\":\"old\"}")))
                .isInstanceOf(PasswordMustBeDifferentException.class);
        verify(this.users, never()).saveAndFlush(any());
    }

    @Test
    void aRecentPasswordCannotBeUsedAgain() {
        when(this.configuration.getPasswordReuseRestrictionCount()).thenReturn(3);
        final ArgumentCaptor<Pageable> page = previousPasswordMatches(true);

        assertThatThrownBy(() -> this.service.changeUserPassword(USER_ID, command("{\"password\":\"new\"}")))
                .isInstanceOf(PasswordPreviouslyUsedException.class);
        assertThat(page.getValue().getPageSize()).isEqualTo(3);
        assertThat(page.getValue().getSort().getOrderFor("removalDate").isDescending()).isTrue();
        assertThat(this.user.getPassword()).isEqualTo(OLD_HASH);
        verify(this.users, never()).saveAndFlush(any());
    }

    @Test
    void aReuseCountOfZeroChecksTheWholeHistory() {
        when(this.configuration.getPasswordReuseRestrictionCount()).thenReturn(0);
        final ArgumentCaptor<Pageable> page = previousPasswordMatches(false);

        this.service.changeUserPassword(USER_ID, command("{\"password\":\"new\"}"));

        assertThat(page.getValue().getPageSize()).isEqualTo(Integer.MAX_VALUE);
        assertThat(this.user.getPassword()).isEqualTo(NEW_HASH);
    }

    // delete and authenticator reset

    @Test
    void aDeletedUserLosesAccessAndRoles() {
        this.service.deleteUser(USER_ID);

        assertThat(this.user.isDeleted()).isTrue();
        assertThat(this.user.isEnabled()).isFalse();
        assertThat(this.user.getRoles()).isEmpty();
        assertThat(this.user.getUsername()).isEqualTo("20_DELETED_jane");
        verify(this.users).save(this.user);
    }

    @Test
    void anAuthenticatorResetClearsTheEnrolment() {
        this.user.stageTotpSecret("encrypted");
        this.user.confirmTotpEnrollment();

        this.service.resetUserTotp(USER_ID);

        assertThat(this.user.isTotpEnabled()).isFalse();
        assertThat(this.user.getTotpSecret()).isNull();
        verify(this.users).save(this.user);
    }

    @Test
    void aDeletedUserCannotBeDeletedOrResetAgain() {
        this.user.delete();

        assertThatThrownBy(() -> this.service.deleteUser(USER_ID)).isInstanceOf(UserNotFoundException.class);
        assertThatThrownBy(() -> this.service.resetUserTotp(USER_ID)).isInstanceOf(UserNotFoundException.class);
        verify(this.users, never()).save(any());
    }

    // who may manage whom

    @Test
    void anItAdministratorGivesOrdinaryRolesTheyDoNotHold() {
        signInAsItAdministrator();
        final Role loanOfficer = role(8L, "APPROVE_LOAN");

        this.service.updateUser(USER_ID, command("{\"roles\":[\"8\"]}"));

        assertThat(this.user.getRoles()).containsExactly(loanOfficer);
    }

    @Test
    void anItAdministratorCannotGiveAProtectedRole() {
        signInAsItAdministrator();
        when(this.offices.findOneWithNotFoundDetection(OFFICE_ID)).thenReturn(this.office);

        assertThatThrownBy(() -> this.service.updateUser(USER_ID, command("{\"roles\":[\"3\",\"4\"]}")))
                .isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(() -> this.service.createUser(command("{\"officeId\":2,\"roles\":[\"1\"]}")))
                .isInstanceOf(NoAuthorizationException.class);
        assertThat(this.user.getRoles()).containsExactly(this.tellerRole);
        verify(this.users, never()).saveAndFlush(any());
        verifyNoInteractions(this.userDomainService);
    }

    @Test
    void aUserWithAProtectedRoleIsLeftToHoldersOfAllFunctions() {
        signInAsItAdministrator();
        final AppUser manager = user(USER_ID, "manager", this.managerRole);
        when(this.users.findById(USER_ID)).thenReturn(Optional.of(manager));

        assertEveryChangeIsRefusedWith(NoAuthorizationException.class);

        signIn(this.admin);
        this.service.updateUser(USER_ID, command("{\"firstname\":\"Janet\"}"));
        assertThat(manager.getFirstname()).isEqualTo("Janet");
    }

    @Test
    void aUserOfAnotherOfficeIsNotFoundEvenWithAllFunctions() {
        this.user.changeOffice(office(6L, ".6."));

        assertEveryChangeIsRefusedWith(UserNotFoundException.class);
    }

    @Test
    void usersCannotBeCreatedInOrMovedToAnOfficeOutsideTheCallersOwn() {
        final Office parent = office(1L, ".");
        when(this.offices.findOneWithNotFoundDetection(1L)).thenReturn(parent);

        assertThatThrownBy(() -> this.service.createUser(command("{\"officeId\":1,\"roles\":[\"3\"]}")))
                .isInstanceOf(NoAuthorizationException.class);
        assertThatThrownBy(() -> this.service.updateUser(USER_ID, command("{\"officeId\":1}")))
                .isInstanceOf(NoAuthorizationException.class);
        assertThat(this.user.getOffice()).isSameAs(this.office);
        verifyNoInteractions(this.userDomainService);
    }

    @Test
    void anItAdministratorMayUpdateTheirOwnDetailsAndPassword() {
        final AppUser itAdministrator = signInAsItAdministrator();
        when(this.users.findById(30L)).thenReturn(Optional.of(itAdministrator));

        this.service.updateUser(30L, command("{\"firstname\":\"Ida\"}"));
        this.service.changeUserPassword(30L, command("{\"password\":\"new\"}"));

        assertThat(itAdministrator.getFirstname()).isEqualTo("Ida");
        assertThat(itAdministrator.getPassword()).isEqualTo(NEW_HASH);
    }

    /** A checker holds only the checker permission, so the right to update the fields is the maker's. */
    @Test
    void anApprovedUpdateIsCheckedAgainstTheMakersPermission() {
        final AppUser maker = user(30L, "it", role(9L, "UPDATE_USER"));
        signIn(user(31L, "checker", role(10L, "READ_USER")));
        final CommandSource submitted = mock(CommandSource.class);
        when(submitted.getMaker()).thenReturn(maker);
        when(this.commandSources.findById(900L)).thenReturn(Optional.of(submitted));
        final String body = "{\"firstname\":\"Janet\"}";

        this.service.updateUser(USER_ID, JsonCommand.fromExistingCommand(900L, body, this.json.parse(body), this.json, "USER", USER_ID,
                null, null, null, null, null, null, null));

        verify(this.validator).validateForUpdate(body, maker);
        assertThat(this.user.getFirstname()).isEqualTo("Janet");
    }

    // helpers

    private AppUser signInAsItAdministrator() {
        final AppUser itAdministrator = user(30L, "it", role(9L, "UPDATE_USER"));
        signIn(itAdministrator);
        return itAdministrator;
    }

    private void assertEveryChangeIsRefusedWith(final Class<? extends Exception> expected) {
        assertThatThrownBy(() -> this.service.updateUser(USER_ID, command("{\"password\":\"new\"}"))).isInstanceOf(expected);
        assertThatThrownBy(() -> this.service.changeUserPassword(USER_ID, command("{\"password\":\"new\"}"))).isInstanceOf(expected);
        assertThatThrownBy(() -> this.service.resetUserTotp(USER_ID)).isInstanceOf(expected);
        assertThatThrownBy(() -> this.service.deleteUser(USER_ID)).isInstanceOf(expected);
        verify(this.users, never()).save(any());
        verify(this.users, never()).saveAndFlush(any());
    }

    private void signIn(final AppUser signedIn) {
        lenient().when(this.context.authenticatedUser()).thenReturn(signedIn);
        lenient().when(this.context.authenticatedUser(any(CommandWrapper.class))).thenReturn(signedIn);
    }

    private JsonCommand command(final String body) {
        return JsonCommand.from(body, this.json.parse(body), this.json, "USER", null, null, null, null, null, null, null, null, null, null,
                null, null, null);
    }

    private JsonCommand newUser(final String sendPasswordToEmail) {
        return command("{\"username\":\"paul\",\"password\":\"Secret1!\",\"firstname\":\"Paul\",\"lastname\":\"Okello\","
                + "\"email\":\"paul@example.org\",\"officeId\":2,\"roles\":[\"3\"],\"sendPasswordToEmail\":" + sendPasswordToEmail + "}");
    }

    private AppUser createdUser(final boolean passwordSentByEmail) {
        final ArgumentCaptor<AppUser> created = ArgumentCaptor.forClass(AppUser.class);
        verify(this.userDomainService).create(created.capture(), eq(passwordSentByEmail));
        return created.getValue();
    }

    private AppUser user(final long id, final String username, final Role role) {
        final AppUser created = new AppUser(this.office, new User(username, OLD_HASH, List.of()), new HashSet<>(Set.of(role)),
                username + "@example.org", "Jane", "Tester", null, false, false);
        created.setId(id);
        return created;
    }

    private Role role(final long id, final String permission) {
        final Role role = new Role("Role " + id, "Role " + id);
        role.setId(id);
        role.updatePermission(
                new Permission("test", permission.substring(permission.indexOf('_') + 1), permission.substring(0, permission.indexOf('_'))),
                true);
        lenient().when(this.roles.findById(id)).thenReturn(Optional.of(role));
        return role;
    }

    private static Office office(final long id, final String hierarchy) {
        final Office office = mock(Office.class);
        lenient().when(office.getHierarchy()).thenReturn(hierarchy);
        lenient().when(office.getId()).thenReturn(id);
        return office;
    }

    private static Staff staff() {
        final Staff staff = mock(Staff.class);
        lenient().when(staff.getId()).thenReturn(STAFF_ID);
        return staff;
    }

    private Staff staffInOffice(final long officeId) {
        final Staff staff = staff();
        when(this.staffRepository.findByOffice(STAFF_ID, officeId)).thenReturn(Optional.of(staff));
        return staff;
    }

    private void lockUser() {
        this.user.updateLoginRetryLimitEnabled(true);
        this.user.registerFailedLoginAttempt(1);
        assertThat(this.user.isAccountNonLocked()).isFalse();
    }

    private ArgumentCaptor<Pageable> previousPasswordMatches(final boolean matches) {
        final AppUserPreviousPassword earlier = new AppUserPreviousPassword(this.user);
        ReflectionTestUtils.setField(earlier, "password", "hash-of-earlier");
        final ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        when(this.previousPasswords.findByUserId(anyLong(), page.capture())).thenReturn(List.of(earlier));
        lenient().when(this.passwordEncoder.matches("new", "hash-of-earlier")).thenReturn(matches);
        return page;
    }

    private String savedHistoryPassword() {
        final ArgumentCaptor<AppUserPreviousPassword> saved = ArgumentCaptor.forClass(AppUserPreviousPassword.class);
        verify(this.previousPasswords).save(saved.capture());
        return saved.getValue().getPassword();
    }

    // failures

    @Test
    void aFailedEmailIsReportedOnTheEmailField() {
        when(this.offices.findOneWithNotFoundDetection(OFFICE_ID)).thenReturn(this.office);
        doThrow(new PlatformEmailSendException(new IllegalStateException("no such mailbox"))).when(this.userDomainService).create(any(),
                any());

        assertThatThrownBy(() -> this.service.createUser(newUser("true"))).isInstanceOfSatisfying(PlatformApiDataValidationException.class,
                e -> assertThat(e.getErrors()).singleElement()
                        .satisfies(error -> assertThat(error.getParameterName()).isEqualTo("email")));
    }

    /** An error without a cause used to end in a NullPointerException, which hid it. */
    @Test
    void anUnknownDatabaseErrorIsReportedAsOneWithOrWithoutACause() {
        lenient().when(this.offices.findOneWithNotFoundDetection(OFFICE_ID)).thenReturn(this.office);
        final List<RuntimeException> failures = List.of(new DataIntegrityViolationException("x", new RuntimeException("other constraint")),
                new PersistenceException("flush", new RuntimeException("other constraint")), new PersistenceException("flush"),
                new PersistenceException("flush", new RuntimeException()));
        for (final RuntimeException failure : failures) {
            doThrow(failure).when(this.userDomainService).create(any(), any());
            doThrow(failure).when(this.users).saveAndFlush(any());

            assertThat(List.<ThrowingCallable>of(() -> this.service.createUser(newUser("false")),
                    () -> this.service.updateUser(USER_ID, command("{\"firstname\":\"" + failure.hashCode() + "\"}")),
                    () -> this.service.changeUserPassword(USER_ID, command("{\"password\":\"new\"}"))))
                    .allSatisfy(change -> assertThatThrownBy(change).hasStackTraceContaining("Unknown data integrity issue"));
        }
    }

    @Test
    void aUserMovesToAnotherOfficeTogetherWithTheStaffMember() {
        this.user.changeStaff(staff());
        final Office newOffice = office(5L, ".2.5.");
        when(this.offices.findOneWithNotFoundDetection(5L)).thenReturn(newOffice);
        staffInOffice(5L);

        this.service.updateUser(USER_ID, command("{\"officeId\":5,\"staffId\":7}"));

        assertThat(this.user.getOffice()).isSameAs(newOffice);
        assertThat(this.user.getStaff().getId()).isEqualTo(STAFF_ID);
    }

    @Test
    void aPasswordSetByAnAdministratorMayStayWhenTheSettingIsOff() {
        this.service.updateUser(USER_ID, command("{\"password\":\"new\"}"));

        assertThat(this.user.getPassword()).isEqualTo(NEW_HASH);
        assertThat(this.user.isPasswordResetRequired()).isFalse();
    }

    @Test
    void aPasswordChangeWithoutAPasswordChangesNothing() {
        assertThat(this.service.changeUserPassword(USER_ID, command("{}")).getChanges()).isNullOrEmpty();
        verify(this.users, never()).saveAndFlush(any());
    }

    @Test
    void theHistoryIsNotCheckedWithoutAReuseSetting() {
        when(this.configuration.getPasswordReuseRestrictionCount()).thenReturn(null);

        this.service.changeUserPassword(USER_ID, command("{\"password\":\"new\"}"));

        verify(this.previousPasswords, never()).findByUserId(anyLong(), any());
        assertThat(savedHistoryPassword()).isEqualTo(OLD_HASH);
    }

    @Test
    void anUpdateWhoseRequestIsGoneIsCheckedAgainstTheSignedInUser() {
        when(this.commandSources.findById(900L)).thenReturn(Optional.empty());
        final String body = "{\"firstname\":\"Janet\"}";

        this.service.updateUser(USER_ID, JsonCommand.fromExistingCommand(900L, body, this.json.parse(body), this.json, "USER", USER_ID,
                null, null, null, null, null, null, null));

        verify(this.validator).validateForUpdate(body, this.admin);
    }
}
