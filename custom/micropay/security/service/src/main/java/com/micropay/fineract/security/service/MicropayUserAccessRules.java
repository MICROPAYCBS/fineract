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

import java.util.Collection;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.Permission;
import org.apache.fineract.useradministration.domain.Role;
import org.apache.fineract.useradministration.exception.UserNotFoundException;

/**
 * Who may change which users and roles.
 * <p>
 * An administrator manages the users of their own office and the offices below it, and may give any ordinary role or
 * permission, including those they do not hold: handing out access is not the same job as using it. Protected
 * permissions, the roles that hold one and the users with such a role are left to holders of ALL_FUNCTIONS, because
 * each of them leads to full access.
 */
final class MicropayUserAccessRules {

    static final String ALL_FUNCTIONS = "ALL_FUNCTIONS";
    private static final Set<String> PROTECTED_CODES = Set.of(ALL_FUNCTIONS, "CHECKER_SUPER_USER", "BYPASS_TWOFACTOR");
    /** Every permission on users, roles and permissions, the _CHECKER ones included, except reading. */
    private static final Pattern MANAGES_ACCESS = Pattern.compile("(?!READ_)[A-Z]+_(USER|ROLE|PERMISSION)(_CHECKER)?");

    private MicropayUserAccessRules() {}

    static boolean isProtected(final Permission permission) {
        final String code = permission.getCode().toUpperCase(Locale.ROOT);
        return PROTECTED_CODES.contains(code) || MANAGES_ACCESS.matcher(code).matches();
    }

    static boolean isProtected(final Role role) {
        return role.getPermissions().stream().anyMatch(MicropayUserAccessRules::isProtected);
    }

    static void requireOfficeInScope(final AppUser currentUser, final Office office) {
        if (!isInScope(currentUser, office)) {
            throw new NoAuthorizationException("User has no authority to manage users of this office");
        }
    }

    /** Users outside the caller's offices are reported as not found, as when they are read. */
    static void requireMayManage(final AppUser currentUser, final AppUser user) {
        if (!isInScope(currentUser, user.getOffice())) {
            throw new UserNotFoundException(user.getId());
        }
        if (!hasAllFunctions(currentUser) && user.getRoles().stream().anyMatch(MicropayUserAccessRules::isProtected)) {
            throw new NoAuthorizationException("User has no authority to manage a user with a protected role");
        }
    }

    static void requireMayGive(final AppUser currentUser, final Collection<Role> roles) {
        roles.forEach(role -> requireMayManage(currentUser, role));
    }

    static void requireMayManage(final AppUser currentUser, final Role role) {
        if (!hasAllFunctions(currentUser) && isProtected(role)) {
            throw new NoAuthorizationException("User has no authority to give or change the protected role: " + role.getName());
        }
    }

    /** Adding to a role the caller holds would widen their own access. */
    static void requireMayAdd(final AppUser currentUser, final Permission permission, final Role role) {
        if (hasAllFunctions(currentUser)) {
            return;
        }
        if (isProtected(permission)) {
            throw new NoAuthorizationException("User has no authority to grant protected permission: " + permission.getCode());
        }
        if (currentUser.getRoles().stream().anyMatch(held -> held.getId().equals(role.getId()))) {
            throw new NoAuthorizationException("User has no authority to add permissions to a role they hold");
        }
    }

    private static boolean hasAllFunctions(final AppUser currentUser) {
        return currentUser.hasAnyPermission(ALL_FUNCTIONS);
    }

    private static boolean isInScope(final AppUser currentUser, final Office office) {
        final String own = currentUser.getOffice().getHierarchy();
        final String other = office.getHierarchy();
        return own != null && other != null && other.startsWith(own);
    }
}
