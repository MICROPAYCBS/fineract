-- Copyright (c) 2026 Micropay. All rights reserved.
-- PROPRIETARY AND CONFIDENTIAL. See the LICENSE file in the root of this repository.
--
-- Lists family members that may hold details of the member saved before them. Changes nothing.
--
-- Until commit 90533b3746, when a client was created with two or more family members, a detail left out for one member
-- was filled with the value of the member before it. This query compares each member with the one before it for the
-- same client and names the details that are equal. Equal is not proof: relatives do share details. A person must
-- compare the member with the client's file. Personal values are left out of the result on purpose.
--
-- likelihood:
--   1 high   - same first name, date of birth, mobile number or email address, or four or more equal details
--   2 medium - same middle name, qualification, age or profession
--   3 low    - only details that relatives often share (last name, address, gender, marital status, relationship,
--              dependent)
--
-- PostgreSQL, run on each tenant database:
--   psql -d <tenant database> -f find-family-members-with-copied-details.sql

BEGIN TRANSACTION READ ONLY;

WITH pairs AS (
    SELECT f.*,
           lag(f.id) OVER w                         AS previous_id,
           f.firstname = lag(f.firstname) OVER w AND f.firstname <> ''                 AS same_first_name,
           f.date_of_birth = lag(f.date_of_birth) OVER w                               AS same_date_of_birth,
           f.mobile_number = lag(f.mobile_number) OVER w AND f.mobile_number <> ''     AS same_mobile,
           f.email_address = lag(f.email_address) OVER w AND f.email_address <> ''     AS same_email,
           f.middlename = lag(f.middlename) OVER w AND f.middlename <> ''              AS same_middle_name,
           f.qualification = lag(f.qualification) OVER w AND f.qualification <> ''     AS same_qualification,
           f.age = lag(f.age) OVER w                                                   AS same_age,
           f.profession_cv_id = lag(f.profession_cv_id) OVER w                         AS same_profession,
           f.lastname = lag(f.lastname) OVER w AND f.lastname <> ''                    AS same_last_name,
           f.address = lag(f.address) OVER w AND f.address <> ''                       AS same_address,
           f.gender_cv_id = lag(f.gender_cv_id) OVER w                                 AS same_gender,
           f.marital_status_cv_id = lag(f.marital_status_cv_id) OVER w                 AS same_marital_status,
           f.relationship_cv_id = lag(f.relationship_cv_id) OVER w                     AS same_relationship,
           f.is_dependent AND lag(f.is_dependent) OVER w                               AS same_dependent
    FROM m_family_members f
    WINDOW w AS (PARTITION BY f.client_id ORDER BY f.id)
), compared AS (
    SELECT p.*,
           array_remove(ARRAY[
               CASE WHEN same_first_name THEN 'first name' END,
               CASE WHEN same_date_of_birth THEN 'date of birth' END,
               CASE WHEN same_mobile THEN 'mobile number' END,
               CASE WHEN same_email THEN 'email address' END,
               CASE WHEN same_middle_name THEN 'middle name' END,
               CASE WHEN same_qualification THEN 'qualification' END,
               CASE WHEN same_age THEN 'age' END,
               CASE WHEN same_profession THEN 'profession' END,
               CASE WHEN same_last_name THEN 'last name' END,
               CASE WHEN same_address THEN 'address' END,
               CASE WHEN same_gender THEN 'gender' END,
               CASE WHEN same_marital_status THEN 'marital status' END,
               CASE WHEN same_relationship THEN 'relationship' END,
               CASE WHEN same_dependent THEN 'dependent' END], NULL) AS equal_details
    FROM pairs p
    WHERE previous_id IS NOT NULL
), rated AS (
    SELECT c.*,
           CASE WHEN same_first_name OR same_date_of_birth OR same_mobile OR same_email OR cardinality(equal_details) >= 4
                    THEN '1 high'
                WHEN same_middle_name OR same_qualification OR same_age OR same_profession THEN '2 medium'
                ELSE '3 low' END AS likelihood
    FROM compared c
    WHERE cardinality(equal_details) > 0
)
SELECT r.likelihood,
       o.name                                AS office,
       c.id                                  AS client_id,
       c.account_no,
       c.submittedon_date                    AS client_submitted_on,
       r.id                                  AS family_member_id,
       r.previous_id                         AS compared_with_member_id,
       array_to_string(r.equal_details, ', ') AS equal_details
FROM rated r
JOIN m_client c ON c.id = r.client_id
JOIN m_office o ON o.id = c.office_id
ORDER BY r.likelihood, o.name, c.id, r.id;

ROLLBACK;
