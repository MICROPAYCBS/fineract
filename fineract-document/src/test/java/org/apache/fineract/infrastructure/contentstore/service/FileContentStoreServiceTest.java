/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.fineract.infrastructure.contentstore.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.TestConfiguration;
import org.apache.fineract.infrastructure.contentstore.exception.ContentPolicyException;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ContextConfiguration;

@Slf4j
@SpringBootTest
@ContextConfiguration(classes = TestConfiguration.class)
class FileContentStoreServiceTest {

    @Autowired
    private FileContentStoreService fileContentStoreService;

    @Autowired
    private FineractProperties properties;

    @Test
    void upload() {
        setTenant();

        var path = fileContentStoreService.upload("some/path/test.jpg",
                FileContentStoreServiceTest.class.getClassLoader().getResourceAsStream("test.jpg"), "image/jpeg");

        var rootFolder = getRootFolder();

        log.info("Path: {} ({})", path, rootFolder);

        var p = rootFolder.resolve(path);

        log.info("Complete path: {}", p);

        assertTrue(Files.exists(p));
    }

    @AfterEach
    void resetTenant() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void uploadWithLineBreakCannotLeaveTheContentFolder() {
        setTenant();

        // from <root>/documents/clients/1 up to the parent of the tenant folder
        var path = "documents/clients/1/a\n/../../../../../escaped/x.pdf";

        assertThrows(ContentPolicyException.class, () -> fileContentStoreService.upload(path, pdf(), "application/pdf"));
        assertFalse(Files.exists(getRootFolder().resolveSibling("escaped")));
    }

    @Test
    void absolutePathOutsideTheContentFolderIsRefused(@TempDir Path outside) throws IOException {
        setTenant();

        var secret = Files.writeString(outside.resolve("secret.pdf"), "secret");
        var newFile = outside.resolve("folder").resolve("x.pdf");

        assertThrows(ContentPolicyException.class, () -> fileContentStoreService.download(secret.toString()));
        assertThrows(ContentPolicyException.class, () -> fileContentStoreService.delete(secret.toString()));
        assertThrows(ContentPolicyException.class, () -> fileContentStoreService.upload(secret.toString(), pdf(), "application/pdf"));
        assertThrows(ContentPolicyException.class, () -> fileContentStoreService.upload(newFile.toString(), pdf(), "application/pdf"));

        assertEquals("secret", Files.readString(secret));
        assertFalse(Files.exists(newFile.getParent()));
    }

    @Test
    void storedLocationCanBeDownloadedAndDeleted() throws IOException {
        setTenant();

        var location = fileContentStoreService.upload("documents/clients/1/report.pdf", pdf(), "application/pdf");

        try (var content = fileContentStoreService.download(location)) {
            assertEquals("%PDF-1.4\n", new String(content.readAllBytes(), StandardCharsets.UTF_8));
        }

        // locations stored by older versions can be absolute
        var absolute = getRootFolder().resolve(location).toAbsolutePath();
        try (var content = fileContentStoreService.download(absolute.toString())) {
            assertEquals("%PDF-1.4\n", new String(content.readAllBytes(), StandardCharsets.UTF_8));
        }

        fileContentStoreService.delete(location);

        assertFalse(Files.exists(absolute));
    }

    @Test
    void relativePath() {
        var rootPath = Path.of("/tmp/fineract/DefaultDemoTenant");
        var fullPath = Path.of("/tmp/fineract/DefaultDemoTenant/images/staff/1/PwVhJDLHyxUppiby/michael.vorburger-crepes.jpg");
        var relativePath = rootPath.relativize(fullPath);

        assertEquals(Path.of("images/staff/1/PwVhJDLHyxUppiby/michael.vorburger-crepes.jpg"), relativePath);

        log.info("Relative path: {}", relativePath);
    }

    private static ByteArrayInputStream pdf() {
        return new ByteArrayInputStream("%PDF-1.4\n".getBytes(StandardCharsets.UTF_8));
    }

    private Path getRootFolder() {
        return Path.of(properties.getContent().getFilesystem().getRootFolder(),
                ThreadLocalContextUtil.getTenant().getName().replaceAll(" ", "").trim());
    }

    private void setTenant() {
        ThreadLocalContextUtil
                .setTenant(FineractPlatformTenant.builder().id(1L).name("Test Tenant").tenantIdentifier("test-tenant").build());
    }
}
