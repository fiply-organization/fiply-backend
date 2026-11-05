ALTER TABLE email_login_codes DROP CONSTRAINT ck_email_login_codes_purpose;
ALTER TABLE email_login_codes ADD CONSTRAINT ck_email_login_codes_purpose CHECK (
    (purpose = 'LOGIN' AND user_id IS NULL) OR
    (purpose = 'EMAIL_CHANGE' AND user_id IS NOT NULL) OR
    (purpose = 'EMAIL_CHANGE_CURRENT' AND user_id IS NOT NULL) OR
    (purpose = 'ADMIN_ROLE' AND user_id IS NOT NULL)
);
