/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.documentmanagement.api;

import io.swagger.v3.oas.annotations.media.Schema;

final class ImagesApiResourceSwagger {

    private ImagesApiResourceSwagger() {}

    @Schema(description = "Multipart image upload")
    public static final class ImageUploadForm {

        private ImageUploadForm() {}

        @Schema(type = "string", format = "binary", description = "Image file")
        public String file;
    }
}
