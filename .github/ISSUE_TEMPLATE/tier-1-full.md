---
name: "Tier 1 — Full (Epic / Feature / Breaking / Security)"
about: "Template lengkap sesuai docs/rules/17-issue-governance.md untuk Epic, fitur baru, breaking change, atau perubahan security."
title: "[Domain:Module] <Summary>"
labels: ["enhancement"]
assignees: []
---

## Context / Problem
**Business Outcome:** <1–2 kalimat nilai bisnis atau manfaat bagi user.>

<Deskripsi masalah dan latar belakang.>

Referensi: <Link ke parent Epic #id, API Contract, PRD, atau ADR.>

## Scope
### In-Scope
- <API-xx — METHOD /api/v1/... atau deliverable utama>
- <Migrasi database / perubahan kontrak>

### Out-of-Scope
- <Batasan eksplisit untuk mencegah scope creep>

## Technical Specification
- **Domain / Module:** `com.hyperdata.proms.module.<domain>.<feature>`
- **API Endpoints:** `<METHOD /api/v1/...>`
- **Database / Liquibase:** <Tabel, kolom, UUIDv7, dan kebijakan RLS>

## Dependencies
- **Blocked by:** `#<id>` (atau `—`)
- **Blocks:** `#<id>` (atau `—`)

## Acceptance Criteria
- [ ] Given <kondisi awal>, When <aksi>, Then <hasil yang diharapkan>.
- [ ] Given <kondisi edge case / error>, When <aksi>, Then <hasil yang diharapkan>.

## Verification & DoD
- [ ] Targeted unit/integration test: `./mvnw test -Dtest="..."`
- [ ] Architecture test: `./mvnw test -Dtest="*ArchitectureTest*"`
- [ ] Formatting check: `./mvnw spotless:check`
- [ ] OpenAPI / Scalar documentation (`@Tag`, `@Operation`, `@Schema`)
- [ ] Native GitHub relationships (Sub-issues / Dependencies) & assignee sudah diset
- [ ] *(Opsional)* Lampirkan contoh Request/Response sebagai **comment** dalam blok `<details><summary><strong>API-xx</strong></summary>...</details>`
