-- The first Platform Owner is the bootstrap trust root for the separate control plane.
-- This grants the reserved role its reviewed initial permission catalogue; it does not
-- create an operator, assign the role, or enable platform authentication.
INSERT INTO platform_role_permissions (role_id, permission_id)
SELECT platform_role.id, permission.id
  FROM platform_roles platform_role
  JOIN platform_permissions permission
    ON permission.permission_code IN (
      'PLATFORM_OPERATOR_READ',
      'PLATFORM_OPERATOR_INVITE',
      'PLATFORM_OPERATOR_SUSPEND',
      'PLATFORM_OPERATOR_ROLE_ASSIGN',
      'PLATFORM_TENANT_READ',
      'PLATFORM_TENANT_PROVISION',
      'PLATFORM_TENANT_SUSPEND',
      'PLATFORM_TENANT_REACTIVATE',
      'PLATFORM_TENANT_CLOSE',
      'PLATFORM_TENANT_METADATA_READ',
      'PLATFORM_TENANT_METADATA_UPDATE',
      'PLATFORM_SUPPORT_GRANT_CREATE',
      'PLATFORM_SUPPORT_GRANT_REVOKE',
      'PLATFORM_AUDIT_READ',
      'PLATFORM_SECURITY_POLICY_MANAGE',
      'PLATFORM_SUPPORT_GRANT_APPROVE'
    )
 WHERE platform_role.role_code = 'PLATFORM_OWNER'
   AND platform_role.status = 'ACTIVE'
   AND permission.status = 'ACTIVE';
