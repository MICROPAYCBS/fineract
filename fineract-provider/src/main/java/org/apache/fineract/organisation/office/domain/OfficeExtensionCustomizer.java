/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.organisation.office.domain;

import org.eclipse.persistence.descriptors.ClassDescriptor;
import org.eclipse.persistence.descriptors.DescriptorCustomizer;

/**
 * office_id is an assigned primary key (same as m_office.id), not database-generated.
 */
public class OfficeExtensionCustomizer implements DescriptorCustomizer {

    @Override
    public void customize(final ClassDescriptor descriptor) {
        descriptor.setSequenceNumberField(null);
        descriptor.setSequenceNumberName(null);
    }
}
