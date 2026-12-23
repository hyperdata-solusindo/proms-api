---
name: "Tier 2 — Lightweight (Minor / Additive / Small Fix / Docs)"
about: "Template ringkas sesuai docs/rules/17-issue-governance.md untuk perubahan kecil, additive/non-breaking, bug minor, atau dokumentasi."
title: "[Domain:Module] <Summary>"
labels: ["enhancement"]
assignees: []
---

## Context / Problem
**Business Outcome:** <1 kalimat nilai bisnis/UX dari perubahan kecil ini.>

## Scope
### In-Scope
- <Perubahan utama, mis. tambah field X di endpoint Y>

### Out-of-Scope
- <1 bullet hal yang sengaja tidak diubah>

## Technical Specification
- **Domain / Module:** `com.hyperdata.proms.module.<domain>.<feature>`
- **API Endpoint:** `<METHOD /api/v1/...>`
- **Database:** <Tidak ada migrasi baru / ringkas>

## Acceptance Criteria
- [ ] Given <kondisi normal>, When <aksi>, Then <hasil yang diharapkan>.
- [ ] Given <kondisi null / edge case>, When <aksi>, Then <hasil yang diharapkan>.

## Verification & DoD
- [ ] Targeted test: `./mvnw test -Dtest="..."`
- [ ] OpenAPI `@Schema` diperbarui (jika menyentuh DTO/endpoint)
