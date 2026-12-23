-- Copyright (c) 2026 Micropay. All rights reserved. Proprietary and confidential; see LICENSE.
--
-- Runs once, when the Fineract database volume is first created. The image already creates
-- fineract_tenants (POSTGRES_DB); this adds the default tenant's database. Fineract creates the tables.
CREATE DATABASE fineract_default OWNER fineract;
