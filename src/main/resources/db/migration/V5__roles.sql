-- Roles were not enforced before: every existing account without a role becomes an instructor.
INSERT INTO user_role (user_id, role_id)
SELECT ua.id, r.id
FROM user_account ua
JOIN role r ON r.code = 'APP_INSTRUCTOR'
WHERE NOT EXISTS (SELECT 1 FROM user_role ur WHERE ur.user_id = ua.id);
