Baqalati merge conflict resolution files
========================================

These five files combine the local HEAD and origin/feature/multi-tenant-foundation
versions captured during the in-progress merge.

Apply only while the merge is still in progress:
  unzip Baqalati-Merge-Resolved.zip -d ~/Baqalati-Accounting
  cd ~/Baqalati-Accounting
  git add app/src/main/java/com/baqalati/accounting/BaqalatiSyncWorker.kt
  git add sync-core/src/main/kotlin/com/baqalati/sync/EmployeeWritePolicy.kt
  git add sync-core/src/main/kotlin/com/baqalati/sync/SyncEntityPolicy.kt
  git add sync-core/src/test/kotlin/com/baqalati/sync/EmployeeWritePolicyTest.kt
  git add sync-core/src/test/kotlin/com/baqalati/sync/SyncEntityPolicyTest.kt

Do not commit or push until tests and remaining merge status are reviewed.

Notable safety choices:
- Keeps the current Membership object (organizationId/role/permissions).
- Preserves both local and remote employee policy behavior/tests.
- Does not delete pending cash_accounts outbox rows; non-management workers leave
  them queued and do not upload them.
- ACK/conflict status updates target only the exact outbox event id, not all
  earlier rows for the same entity.
- Retains both local stock-update ordering and remote party-update ordering.
