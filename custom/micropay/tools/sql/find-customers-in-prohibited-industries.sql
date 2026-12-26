-- Copyright (c) 2026 Micropay. All rights reserved.
-- PROPRIETARY AND CONFIDENTIAL. See the LICENSE file in the root of this repository.
--
-- Lists active and pending customers in a prohibited industry that is not approved for them. Changes nothing.
--
-- Run it after the industries are marked as prohibited and before require-prohibited-industry-approval is switched on.
-- It needs the table m_client_industry_approval, so the server release with migration 3116 comes first. A sub-industry is
-- prohibited by its own flag or by the flag of its industry, the same as in the server.
--
--   status         active: stays active when the setting is switched on; review the customer, then approve or close
--                  transfer: active, and being moved to another branch; it can be approved once the transfer is finished
--                  pending: cannot be activated without the approval once the setting is on
--   prohibited_by  whether the flag is on the sub-industry, on its industry, or on both
--
-- The second query counts the customers without a sub-industry per branch. The first query cannot find those, whatever
-- their business is. Pending ones cannot be activated until a sub-industry is chosen, once the setting is on.
--
-- MySQL and PostgreSQL, run on each tenant database. The rows hold customer numbers and no names.

SELECT o.name AS office,
       c.id AS client_id,
       c.account_no,
       CASE c.status_enum WHEN 100 THEN 'pending' WHEN 300 THEN 'active' ELSE 'transfer' END AS status,
       c.activation_date,
       i.industry_name AS industry,
       s.sub_industry_name AS sub_industry,
       CASE
           WHEN s.prohibited_flag = 'Y' AND i.prohibited_industry_flag = 'Y' THEN 'both'
           WHEN s.prohibited_flag = 'Y' THEN 'sub-industry'
           ELSE 'industry'
       END AS prohibited_by
FROM m_client c
JOIN m_office o ON o.id = c.office_id
JOIN m_sub_industry s ON s.id = c.sub_industry_id
LEFT JOIN m_industry i ON i.id = s.industry_id
WHERE c.status_enum IN (100, 300, 303, 304)
  AND (s.prohibited_flag = 'Y' OR i.prohibited_industry_flag = 'Y')
  AND NOT EXISTS (SELECT 1 FROM m_client_industry_approval a
                  WHERE a.client_id = c.id AND a.sub_industry_id = c.sub_industry_id)
ORDER BY o.name, i.industry_name, s.sub_industry_name, c.id;

SELECT o.name AS office,
       sum(CASE WHEN c.status_enum = 100 THEN 0 ELSE 1 END) AS active_without_sub_industry,
       sum(CASE WHEN c.status_enum = 100 THEN 1 ELSE 0 END) AS pending_without_sub_industry
FROM m_client c
JOIN m_office o ON o.id = c.office_id
WHERE c.status_enum IN (100, 300, 303, 304)
  AND c.sub_industry_id IS NULL
GROUP BY o.id, o.name
ORDER BY o.name;
