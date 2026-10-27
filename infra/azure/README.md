# MediCare Azure demo foundation

> **Migration evidence update (2026-10-28):** the 2026-10-23 PostgreSQL
> rehearsal below covered the then-current V42/V43 revisions only. A separate
> 2026-10-26 replay applied current V42–V44 from a clean V41 schema on
> disposable PostgreSQL 16.15, then created a synthetic custom-format dump,
> restored it to a second database, matched all 42 Flyway history/checksum
> entries, and validated all 44 migration files with no pending migration.
> This is local synthetic evidence only; it does not validate a hosted target,
> off-site recovery, or production RPO/RTO. See `PROJECT_HANDOFF.md` for the
> detailed record.

This is a separate, opt-in Azure deployment path. It does not replace Docker Compose for local work, and no Azure resources are created merely by adding these files.

## Chosen shape

- Azure Container Apps Consumption for the Java 17 backend: 0.5 vCPU / 1 GiB, max 1 replica, min 0 outside demos. During a live demo, deploy with `minReplicas=1` temporarily to avoid cold start, then redeploy with `minReplicas=0`.
- Private Azure Blob container, Standard LRS / Hot tier, with anonymous access and Shared Key authentication disabled. The app uses a user-assigned managed identity and `Storage Blob Data Contributor`.
- ACR Basic with admin credentials and anonymous pull disabled; its HTTPS endpoint remains publicly reachable, but image pulls require `AcrPull` through the managed identity. This is authenticated registry access, not a private endpoint.
- No Azure PostgreSQL or Redis: continue using the existing Neon and Upstash services in Singapore.
- AI and OCR are disabled in the cloud app configuration. No VM, NAT Gateway, private endpoint, or Log Analytics workspace is provisioned by these templates.
- Region: `malaysiawest` is only the current synthetic-demo template default; it is not an approved production data location. The owner originally named Southeast Asia, and legal/data-residency review is still required before any real-data region is selected.

`main.bicep` provisions only shared foundation resources. `backend.bicep` is a second deployment stage because the application image must first be built and pushed to ACR. The two templates derive the same resource names from the subscription, resource group, region, and `environmentName`.

## Before provisioning

1. Confirm the Azure for Students balance and review Cost Management immediately before provisioning. The existing subscription also has resources outside this project, so the credit balance is not a per-project budget.
2. Recheck the `ManagedEnvironmentCount` quota for Azure Container Apps in the intended region immediately before any separately approved demo deployment. Azure MCP read-only checks on 2026-10-28 still returned `limit=0, used=0` in both Malaysia West and Southeast Asia; treat ACA provisioning as blocked until Azure confirms positive allocation or an approved quota request is in place. Region support alone does not guarantee subscription quota.
3. Complete any required MFA challenge for Azure resource write actions. Do not weaken or bypass the subscription's MFA policy.
4. Do not create a resource group until the owner separately approves this isolated synthetic-demo deployment. If approved later, use a new resource group named `rg-medicare-demo-mw` in `Malaysia West`; do not reuse or modify `Kiet` or `NetworkWatcherRG`.
5. Bicep compilation of `main.bicep` and `backend.bicep` passed locally with Bicep CLI 0.48.1 on 2026-10-16. Run Azure deployment `what-if` only after the owner approves this demo path and an isolated deployment context exists. The last project resource-group check on 2026-10-16 found none; recheck before proceeding.
6. Build and locally smoke-test `apps/backend/Dockerfile`, push an immutable image tag to the authenticated registry, allow the ACR/Blob role assignments to propagate, and then deploy `backend.bicep` with secure values supplied through a protected deployment environment. Do not commit populated parameter files or pass secrets in shell history.
7. Verify health, login, role isolation, eKYC authorization, media upload/read/delete, email, and database/Redis connectivity before pointing the RN app at the cloud API.

### Database migration boundary

Production runtime policy hard-forces Flyway off and Hibernate schema
validation, even if an environment override attempts to change them. Do not
enable Flyway on ordinary backend replicas. The
backend artifact now has a one-shot, migration-only mode:

```text
java -jar medicare-backend.jar --spring.profiles.active=prod --run-database-migrations --confirm-migration-run
```

It requires separate `MIGRATION_DATASOURCE_URL`,
`MIGRATION_DATASOURCE_USERNAME`, and `MIGRATION_DATASOURCE_PASSWORD` values;
the JDBC URL must be PostgreSQL, `SPRING_DATASOURCE_USERNAME` must be explicitly
set, and the migration username must differ from it. Missing runtime identity
fails closed before connecting. It forces Flyway
validation, disables baseline and clean, restricts migrations to the packaged
`db/migration` directory, and starts without the API, JPA/Hibernate, or Redis.
Do not put these migration credentials on ordinary app replicas. The
migration-only entrypoint and then-current V42/V43 revisions were rehearsed on
2026-10-23 against disposable PostgreSQL 16.15 databases containing synthetic
rows. That historical replay did not cover the subsequent V42/V43 hardening or
V44. The separate 2026-10-26 local replay applied the current V42–V44 set and
verified a synthetic backup/restore and restored Flyway history. Neither replay
inspected or changed any shared, staging, or production database, and no
hosting migration job is wired. Before a real target connection, review
that target's schema/Flyway history, back it up, rehearse the reviewed
migration plan on a production-like disposable database, and document
recovery/forward-fix. Keep baseline disabled unless an existing non-empty
schema has a separately reviewed and rehearsed baseline plan. Do not deploy a
backend revision requiring these migrations until the target-specific review
and rehearsal are complete.

The app keeps the existing `/media/files/...` URLs. Article images are proxied by the backend; eKYC files remain private and pass the existing owner/admin checks before the backend reads Blob Storage. Existing local media files are not automatically copied to the cloud. If any real identity/health documents need migration, plan that separately with synthetic-data validation and explicit confirmation.

The backend template sets `AZURE_CLIENT_ID` to the single user-assigned identity attached to the app so both the Blob SDK and managed-identity image pull target the intended identity. For a live demo, pass `--parameters minReplicas=1`; scale back to zero after the session to reduce idle compute use.

## Cost and operating notes

Container Apps Consumption can scale to zero; actual cost still depends on active compute, requests, registry storage, Blob capacity/transactions/egress, and existing subscription resources. Cost budgets/alerts are notifications, not a hard spending cap. ACR Basic is a recurring resource; remove the demo deployment only after confirming its exact resource group and preserving any data that must remain.

The environment uses `destination: 'none'` to avoid a billable Log Analytics workspace. This sacrifices retained central logs; live console logs and health endpoints remain available for demo troubleshooting. If retained logs become necessary, estimate ingestion and retention costs before enabling them.

### Latest read-only subscription check (2026-10-28)

Azure MCP rechecked quotas in Southeast Asia and Malaysia West. Container Apps
`ManagedEnvironmentCount` remains at limit 0 / used 0 in both regions. VM quota
is `Standard_B1s` 4 / used 0 and `Standard_B2s_v2` 10 / used 0 in both regions;
quota does not guarantee regional capacity or production suitability. Azure
Retail Pricing returned Linux consumption rates of B1s at USD 0.0132/hour in
Southeast Asia (~USD 9.64 at 730 hours) and USD 0.0119/hour in Malaysia West
(~USD 8.69); B2s_v2 in Southeast Asia was USD 0.106/hour (~USD 77.38). No
B2s_v2 price row was returned for Malaysia West. All prices are compute only
and exclude storage disks, IP/network, egress, database, Redis, Blob, backup,
observability, tax, and other subscription usage. Azure for Students credit is
not a spending cap; the current balance and expiry were not available through
MCP. Project resource-group state was last checked on 2026-10-16 and was not
rechecked in this read-only pass. See `PRODUCTION_DECISION_REGISTER.md` for
proposals pending owner/legal/clinical approval.

Read-only Azure Bicep schema checks on 2026-10-16 confirmed that the declared
API versions for Container Apps, managed environments, Storage Accounts,
Container Registry, user-assigned identities, and role assignments match the
schema service's current versions. Bicep CLI 0.48.1 compiled both templates
successfully; its package hash matched the official release asset and the
temporary compiler was removed after verification. Active CI now repeats the
compilation using the checksum-verified official Linux package. No Azure
deployment `what-if` was run because the hosting/data topology remains pending
and the project resource-group state was not rechecked. Do not provision without
separate owner approval.
