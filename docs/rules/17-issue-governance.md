# 17. GitHub Issue Governance & Enterprise Standards

> **CRITICAL DIRECTIVE**: Every GitHub Issue created in `proms-api` (by humans or AI agents) MUST follow this enterprise governance standard so that requirements, scope, dependencies, and acceptance criteria are unambiguous and auditable.

---

## 1. Title Convention

All issues MUST use the `[Domain:Module]` prefix followed by a concise imperative or descriptive summary:

- **Epic**: `[<Domain>:Epic] <Summary>` (e.g., `[Chat:Epic] Implementasi Backend API Fitur Chat (PROMS Mobile v1)`)
- **Feature / Story**: `[<Domain>:<Module>] <Summary>` (e.g., `[Chat:Channel] Channel Management, Direct Chat & Membership`)
- **Bug**: `[<Domain>:<Module>] Fix <Bug Summary>`
- **Docs / Governance**: `[Docs:Governance] <Summary>`

---

## 2. Label Taxonomy

Every issue MUST carry appropriate labels from the repository taxonomy:

- **Type / Role**: `epic`, `enhancement`, `bug`, `documentation`
- **Domain**: `domain:<name>` (e.g., `domain:chat`, `domain:workspace`, `domain:work`)
- **Priority**: `priority:high`, `priority:medium` (or `priority:low`)
- **Cross-Cutting**: `security` (when RLS, auth, IDOR, upload, or rate limiting is involved)

---

## 3. Mandatory Issue Structure (2-Tier Depth)

To keep governance auditable without slowing down small changes, issue body depth follows two tiers:

- **Tier 1 — Full (Epics, Features/Stories, Breaking Changes, Security)**: MUST include all sections below in full detail, including BDD acceptance criteria and native GitHub relationships.
- **Tier 2 — Lightweight (Minor/Additive Enhancements, Small Bug Fixes, Docs)**: Uses the same section skeleton, kept concise (1–2 lines or bullets per section). `Dependencies` and collapsible API `<details>` comments may be omitted when not applicable.

### Section Order

1. **`## Context / Problem`**
   - **`**Business Outcome:**`** 1–2 sentences explaining the business or user value.
   - Problem statement & background context.
   - `Referensi:` link to parent Epic (`#id`), API Contract, PRD, or ADR.
2. **`## Scope`**
   - **`### In-Scope`**: Explicit list of endpoints (`API-xx — METHOD /path`), migrations, or deliverables.
   - **`### Out-of-Scope`**: Explicit boundaries to prevent scope creep.
3. **`## Technical Specification`**
   - **Domain / Module**: Target package (`com.hyperdata.proms.module.<domain>.<feature>`).
   - **API Endpoints**: Full `/api/v1/...` paths.
   - **Database / Liquibase**: Tables, columns, UUIDv7, and RLS policies.
4. **`## Dependencies`** *(optional for Tier 2 if none)*
   - `Blocked by:` `#id` (or `—`)
   - `Blocks:` `#id` (or `—`)
5. **`## Acceptance Criteria`**
   - Written as `- [ ]` checkboxes using BDD **Given / When / Then** format.
6. **`## Verification & DoD`**
   - Written as `- [ ]` checkboxes covering targeted tests (`./mvnw test -Dtest="..."`), `./mvnw spotless:check`, `./mvnw test -Dtest="*ArchitectureTest*"`, and OpenAPI/Scalar documentation.

---

## 4. Native GitHub Relationships & Assignment

- **Sub-issues (Epics)**: Epics MUST link child stories using GitHub's native **Sub-issues** API (`POST /repos/{owner}/{repo}/issues/{epic}/sub_issues`), not just text mentions.
- **Dependencies**: Blocking relationships MUST be registered using GitHub's native **Dependencies** (`POST /repos/{owner}/{repo}/issues/{num}/dependencies/blocked_by`).
- **Assignee**: Automatically assign the issue to the creator/PIC (`--add-assignee`).

---

## 5. API Request / Response Attachment Standard

- **Epic**: Attach or link the master API contract summary (all endpoints in the epic).
- **Sub-issues**: Post the detailed **Request & Response** (headers, query params, JSON payloads, and error codes) as a **comment** on each sub-issue, wrapped in collapsible `<details><summary><strong>API-xx</strong></summary>...</details>` blocks so the main issue description stays clean and scannable.
