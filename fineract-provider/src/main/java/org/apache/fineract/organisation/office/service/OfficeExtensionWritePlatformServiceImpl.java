/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.organisation.office.service;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.organisation.office.domain.OfficeExtension;
import org.apache.fineract.organisation.office.domain.OfficeExtensionRepository;
import org.apache.fineract.organisation.staff.domain.StaffRepository;
import org.apache.fineract.organisation.staff.exception.StaffNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OfficeExtensionWritePlatformServiceImpl implements OfficeExtensionWritePlatformService {

    public static final String BRANCH_PROFILE = "branchProfile";
    public static final String OFFICE_CODE = "officeCode";
    public static final String BRANCH_TYPE = "branchType";
    public static final String REGION_CODE = "regionCode";
    public static final String ADDRESS = "address";
    public static final String CITY = "city";
    public static final String COUNTRY_CODE = "countryCode";
    public static final String PHONE_NO = "phoneNo";
    public static final String EMAIL_ADDRESS = "emailAddress";
    public static final String MANAGER_STAFF_ID = "managerStaffId";
    public static final String SWIFT_CODE = "swiftCode";
    public static final String LATITUDE = "latitude";
    public static final String LONGITUDE = "longitude";
    public static final String CASH_LIMIT = "cashLimit";
    public static final String WORKING_HOURS = "workingHours";
    public static final String STATUS = "status";

    private final OfficeExtensionRepository officeExtensionRepository;
    private final StaffRepository staffRepository;
    private final FromJsonHelper fromApiJsonHelper;

    @Override
    @Transactional
    public Map<String, Object> saveOrUpdate(final Long officeId, final Map<String, Object> branchProfileFields) {
        if (branchProfileFields == null) {
            return Map.of();
        }
        final JsonObject branchProfile = toJsonObject(branchProfileFields);
        final boolean isNew = !this.officeExtensionRepository.existsById(officeId);
        final OfficeExtension extension = this.officeExtensionRepository.findById(officeId).orElseGet(() -> {
            final OfficeExtension created = new OfficeExtension();
            created.setId(officeId);
            return created;
        });

        final Map<String, Object> changes = new HashMap<>();
        if (branchProfile.has(OFFICE_CODE)) {
            final String officeCode = this.fromApiJsonHelper.extractStringNamed(OFFICE_CODE, branchProfile);
            if (officeCode != null && this.officeExtensionRepository.existsByOfficeCodeAndIdNot(officeCode, officeId)) {
                throw new PlatformDataIntegrityException("error.msg.office.duplicate.code",
                        "Office with code `" + officeCode + "` already exists.", OFFICE_CODE, officeCode);
            }
            if (valueChanged(extension.getOfficeCode(), officeCode)) {
                extension.setOfficeCode(officeCode);
                changes.put(OFFICE_CODE, officeCode);
            }
        }
        patchString(branchProfile, BRANCH_TYPE, extension::getBranchType, extension::setBranchType, changes);
        patchString(branchProfile, REGION_CODE, extension::getRegionCode, extension::setRegionCode, changes);
        patchString(branchProfile, ADDRESS, extension::getAddress, extension::setAddress, changes);
        patchString(branchProfile, CITY, extension::getCity, extension::setCity, changes);
        patchString(branchProfile, COUNTRY_CODE, extension::getCountryCode, extension::setCountryCode, changes);
        patchString(branchProfile, PHONE_NO, extension::getPhoneNo, extension::setPhoneNo, changes);
        patchString(branchProfile, EMAIL_ADDRESS, extension::getEmailAddress, extension::setEmailAddress, changes);
        patchString(branchProfile, SWIFT_CODE, extension::getSwiftCode, extension::setSwiftCode, changes);
        patchString(branchProfile, LATITUDE, extension::getLatitude, extension::setLatitude, changes);
        patchString(branchProfile, LONGITUDE, extension::getLongitude, extension::setLongitude, changes);
        patchString(branchProfile, WORKING_HOURS, extension::getWorkingHours, extension::setWorkingHours, changes);
        patchString(branchProfile, STATUS, extension::getStatus, extension::setStatus, changes);
        if (branchProfile.has(MANAGER_STAFF_ID)) {
            final Long managerStaffId = this.fromApiJsonHelper.extractLongNamed(MANAGER_STAFF_ID, branchProfile);
            if (managerStaffId != null && !this.staffRepository.existsById(managerStaffId)) {
                throw new StaffNotFoundException(managerStaffId);
            }
            if (valueChanged(extension.getManagerStaffId(), managerStaffId)) {
                extension.setManagerStaffId(managerStaffId);
                changes.put(MANAGER_STAFF_ID, managerStaffId);
            }
        }
        if (branchProfile.has(CASH_LIMIT)) {
            final var cashLimit = this.fromApiJsonHelper.extractBigDecimalWithLocaleNamed(CASH_LIMIT, branchProfile);
            if (valueChanged(extension.getCashLimit(), cashLimit)) {
                extension.setCashLimit(cashLimit);
                changes.put(CASH_LIMIT, cashLimit);
            }
        }
        if (!changes.isEmpty() || isNew) {
            if (extension.getId() == null) {
                extension.setId(officeId);
            }
            this.officeExtensionRepository.saveAndFlush(extension);
        }
        return changes;
    }

    // The request object arrives as a map (the typed office requests); the field readers below take JSON. Numbers are
    // written in plain notation, as a client sends them, so a large cash limit is not read as 1.0E7.
    private static JsonObject toJsonObject(final Map<String, Object> fields) {
        final JsonObject json = new JsonObject();
        fields.forEach((name, value) -> {
            if (value == null) {
                json.add(name, JsonNull.INSTANCE);
            } else if (value instanceof Number number) {
                json.addProperty(name, new BigDecimal(number.toString()).toPlainString());
            } else if (value instanceof Boolean bool) {
                json.addProperty(name, bool);
            } else {
                json.addProperty(name, value.toString());
            }
        });
        return json;
    }

    private void patchString(final JsonObject json, final String paramName, final java.util.function.Supplier<String> getter,
            final java.util.function.Consumer<String> setter, final Map<String, Object> changes) {
        if (json.has(paramName)) {
            final String value = this.fromApiJsonHelper.extractStringNamed(paramName, json);
            if (valueChanged(getter.get(), value)) {
                setter.accept(value);
                changes.put(paramName, value);
            }
        }
    }

    private boolean valueChanged(final Object oldValue, final Object newValue) {
        if (oldValue == null) {
            return newValue != null;
        }
        return !oldValue.equals(newValue);
    }
}
