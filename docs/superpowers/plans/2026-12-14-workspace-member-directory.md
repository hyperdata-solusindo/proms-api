# Workspace Member Directory & Invite Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Implement `GET /api/v1/directory/members`, `POST /api/v1/workspace/members`, and `WorkspaceMemberClient` for cross-module member lookup (Issue #12).

**Architecture:** New `com.hyperdata.proms.module.workspace` module following 2-Layer Modular Monolith. Directory lookup delegates to `UserClient` (`module.identity.client.contract`). Invitations are persisted in `workspace_invitations` with UUIDv7, PostgreSQL RLS, YAVI validation, MapStruct, and `Messages.get(...)`.

**Tech Stack:** Java 21, Spring Boot 4.1.x, PostgreSQL 16 + Liquibase, YAVI, MapStruct, OpenAPI/Scalar, JUnit 5 + Mockito + MockMvc (`standaloneSetup`).

**Spec:** `docs/superpowers/specs/2026-12-14-workspace-member-directory-design.md`

## Global Constraints
- Branch: `feat/workspace-member-directory` from `dev` (never commit directly to `main` or `dev`).
- DTOs: Java 21 `record` only (no JPA `@Entity` leakage).
- Entities: `@Getter`, `@Setter`, `@NoArgsConstructor`, `@AllArgsConstructor(access = AccessLevel.PROTECTED)`, `@UuidGenerator(style = UuidGenerator.Style.VERSION_7)`, `@PrePersist`/`@PreUpdate`.
- Zero Magic Strings: constants in `constant/` (`WorkspaceInvitationStatus`, `WorkspaceRole`), user-facing messages via `Messages.get(...)`.
- Cross-module calls: only via `*Client` interfaces (`UserClient`), never foreign `*Service` or `*Repository`.

---

### Task 1: Database & Liquibase Migration (`workspace_invitations` + RLS)
**Files:**
- Create: `src/main/resources/db/changelog/changes/11-workspace-invitations.sql`
- Modify: `src/main/resources/db/changelog/db.changelog-master.yaml`

- [ ] **Step 1**: Add `11-workspace-invitations.sql` creating `workspace_invitations` (`id`, `tenant_id`, `email`, `role`, `status`, `invited_by`, `expires_at`, `created_at`, `updated_at`, `deleted_at`), index on `(tenant_id, email)`, and PostgreSQL RLS policy isolating `tenant_id = current_setting('app.tenant_id')::uuid`.
- [ ] **Step 2**: Register `11-workspace-invitations.sql` in `db.changelog-master.yaml`.

### Task 2: Domain Constants, Entity, Repository & Mapper
**Files:**
- Create: `src/main/java/com/hyperdata/proms/module/workspace/member/constant/WorkspaceInvitationStatus.java`
- Create: `src/main/java/com/hyperdata/proms/module/workspace/member/constant/WorkspaceRole.java`
- Create: `src/main/java/com/hyperdata/proms/module/workspace/member/entity/WorkspaceInvitation.java`
- Create: `src/main/java/com/hyperdata/proms/module/workspace/member/repository/WorkspaceInvitationRepository.java`
- Create: `src/main/java/com/hyperdata/proms/module/workspace/member/mapper/WorkspaceInvitationMapper.java`

- [ ] **Step 1**: Create `WorkspaceInvitationStatus` (`PENDING`, `ACCEPTED`, `EXPIRED`, `REVOKED`) and `WorkspaceRole` (`OWNER`, `ADMIN`, `MEMBER`) as `public final class` with private constructor.
- [ ] **Step 2**: Create `WorkspaceInvitation` entity with UUIDv7, `@PrePersist`/`@PreUpdate`, no `@Data`.
- [ ] **Step 3**: Create `WorkspaceInvitationRepository` with Level 2 `@Query` JPQL (Java Text Blocks) `existsActiveInvitationByTenantAndEmail(...)`.
- [ ] **Step 4**: Create `WorkspaceInvitationMapper` with `componentModel = "spring"`, `unmappedTargetPolicy = ReportingPolicy.IGNORE`.

### Task 3: Public Client Contract (`WorkspaceMemberClient`)
**Files:**
- Create: `src/main/java/com/hyperdata/proms/module/workspace/client/dto/WorkspaceMemberDto.java`
- Create: `src/main/java/com/hyperdata/proms/module/workspace/client/contract/WorkspaceMemberClient.java`
- Create: `src/main/java/com/hyperdata/proms/module/workspace/client/impl/WorkspaceMemberClientImpl.java`

- [ ] **Step 1**: Create `WorkspaceMemberDto` record and `WorkspaceMemberClient` interface (`List<WorkspaceMemberDto> findMembersByIds(Collection<UUID> userIds)`).
- [ ] **Step 2**: Implement `WorkspaceMemberClientImpl` delegating to `UserClient.findSummariesByIds(userIds)`.

### Task 4: DTOs, YAVI Validation, Service & Controllers (TDD)
**Files:**
- Create: `src/main/java/com/hyperdata/proms/module/workspace/member/dto/DirectoryMemberResponse.java`
- Create: `src/main/java/com/hyperdata/proms/module/workspace/member/dto/InviteMemberRequest.java`
- Create: `src/main/java/com/hyperdata/proms/module/workspace/member/dto/WorkspaceInvitationResponse.java`
- Create: `src/main/java/com/hyperdata/proms/module/workspace/member/service/WorkspaceMemberService.java`
- Create: `src/main/java/com/hyperdata/proms/module/workspace/member/controller/DirectoryMemberController.java`
- Create: `src/main/java/com/hyperdata/proms/module/workspace/member/controller/WorkspaceMemberController.java`
- Test: `src/test/java/com/hyperdata/proms/module/workspace/member/WorkspaceMemberServiceTest.java`
- Test: `src/test/java/com/hyperdata/proms/module/workspace/member/WorkspaceMemberControllerTest.java`

- [ ] **Step 1**: Write failing unit tests in `WorkspaceMemberServiceTest` (directory search, admin/owner invite success, non-admin `403`, duplicate invite).
- [ ] **Step 2**: Run `./mvnw test -Dtest="com.hyperdata.proms.module.workspace.member.*Test"` and confirm failure.
- [ ] **Step 3**: Implement DTOs (with YAVI validator on `InviteMemberRequest`), `WorkspaceMemberService`, `DirectoryMemberController`, and `WorkspaceMemberController` (with OpenAPI `@Tag`, `@Operation`, `@ApiResponses`, `@Schema`).
- [ ] **Step 4**: Write `WorkspaceMemberControllerTest` using `standaloneSetup` + BDD `@DisplayName`.
- [ ] **Step 5**: Run targeted tests, `./mvnw spotless:apply`, and `./mvnw test -Dtest="*ArchitectureTest*"` until all pass.
