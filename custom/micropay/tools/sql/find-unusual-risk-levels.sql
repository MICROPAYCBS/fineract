-- Copyright (c) 2026 Micropay. All rights reserved.
-- PROPRIETARY AND CONFIDENTIAL. See the LICENSE file in the root of this repository.
--
-- Lists risk levels of sectors, industries and sub-industries that are not exactly LOW, MEDIUM or HIGH. Changes nothing.
--
-- These levels are free text. The customer risk score understands a few other spellings (Moderate, H, Very High), but
-- counts anything else as no risk, so its customers can score too low. Those are the rows with counts_as NO RISK.
--
--   counts_as      how the risk score reads the value; for a value it understands, also the level to correct it to
--   used_in_score  yes: the score uses this value
--                  no: it is not used (sectors, credit risk, and a general level next to an AML level that is understood)
--                  prohibited: the record is marked as prohibited and counts as HIGH whatever its level is
--   customers      customers, of any status, whose sub-industry is this one or lies under this industry or sector.
--                  For industries and sectors they are counted again on the row of the sub-industry.
--
-- MySQL and PostgreSQL, run on each tenant database. No rows: all levels are LOW, MEDIUM, HIGH or not filled in.

SELECT v.record_type,
       v.id,
       v.code,
       v.name,
       v.status,
       v.field,
       v.stored_value,
       CASE
           WHEN v.level_key IN ('HIGH', 'VERY_HIGH', 'H', 'VH', 'PROHIBITED') THEN 'HIGH'
           WHEN v.level_key IN ('MEDIUM', 'MODERATE', 'M') THEN 'MEDIUM'
           WHEN v.level_key IN ('LOW', 'VERY_LOW', 'L', 'VL') THEN 'LOW'
           WHEN v.level_key = '' THEN 'not filled in'
           ELSE 'NO RISK'
       END AS counts_as,
       CASE
           WHEN v.field = 'credit risk' OR v.record_type = 'sector' THEN 'no'
           WHEN v.prohibited = 'Y' THEN 'prohibited'
           WHEN v.field = 'general' AND v.aml_key IN ('HIGH', 'VERY_HIGH', 'H', 'VH', 'PROHIBITED', 'MEDIUM', 'MODERATE', 'M',
                                                      'LOW', 'VERY_LOW', 'L', 'VL') THEN 'no'
           ELSE 'yes'
       END AS used_in_score,
       CASE v.record_type
           WHEN 'sub-industry' THEN (SELECT count(*) FROM m_client c WHERE c.sub_industry_id = v.id)
           WHEN 'industry' THEN (SELECT count(*) FROM m_client c JOIN m_sub_industry x ON x.id = c.sub_industry_id
                                 WHERE x.industry_id = v.id)
           ELSE (SELECT count(*) FROM m_client c JOIN m_sub_industry x ON x.id = c.sub_industry_id
                 JOIN m_industry y ON y.id = x.industry_id WHERE y.sector_id = v.id)
       END AS customers
FROM (SELECT r.*,
             upper(replace(trim(r.stored_value), ' ', '_')) AS level_key,
             upper(replace(trim(coalesce(r.aml_value, '')), ' ', '_')) AS aml_key
      FROM (SELECT 'sector' AS record_type, id, sector_code AS code, sector_name AS name, status, 'general' AS field,
                   risk_level AS stored_value, NULL AS aml_value, 'N' AS prohibited
            FROM m_sector
            UNION ALL
            SELECT 'industry', id, industry_code, industry_name, status, 'general', risk_level, aml_risk_level,
                   prohibited_industry_flag
            FROM m_industry
            UNION ALL
            SELECT 'industry', id, industry_code, industry_name, status, 'AML', aml_risk_level, aml_risk_level,
                   prohibited_industry_flag
            FROM m_industry
            UNION ALL
            SELECT 'industry', id, industry_code, industry_name, status, 'credit risk', credit_risk_level, aml_risk_level,
                   prohibited_industry_flag
            FROM m_industry
            UNION ALL
            SELECT 'sub-industry', id, sub_industry_code, sub_industry_name, status, 'general', risk_level, aml_risk_level,
                   prohibited_flag
            FROM m_sub_industry
            UNION ALL
            SELECT 'sub-industry', id, sub_industry_code, sub_industry_name, status, 'AML', aml_risk_level, aml_risk_level,
                   prohibited_flag
            FROM m_sub_industry
            UNION ALL
            SELECT 'sub-industry', id, sub_industry_code, sub_industry_name, status, 'credit risk', credit_risk_level,
                   aml_risk_level, prohibited_flag
            FROM m_sub_industry) r
      -- md5, because MySQL otherwise takes 'low' and 'LOW ' for LOW
      WHERE r.stored_value IS NOT NULL AND md5(r.stored_value) NOT IN (md5('LOW'), md5('MEDIUM'), md5('HIGH'))) v
ORDER BY CASE v.record_type WHEN 'sector' THEN 1 WHEN 'industry' THEN 2 ELSE 3 END, v.name, v.id, v.field;
