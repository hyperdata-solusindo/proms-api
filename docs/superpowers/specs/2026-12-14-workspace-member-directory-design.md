# Design Spec: Workspace Member Directory & Invite (Issue #12)

**Date**: 2026-12-14
**Issue**: [#12](https://github.com/hyperdata-solusindo/proms-api/issues/12) — `[Workspace:Directory] Member Lookup & Invite untuk Chat`
**Epic**: [#6](https://github.com/hyperdata-solusindo/proms-api/issues/6)

## 1. Overview
Provides `GET /api/v1/directory/members` for searching active tenant members, `POST /api/v1/workspace/members` for creating `PENDING` workspace invitations (admin/owner only), and `WorkspaceMemberClient` for cross-module batch member lookup (used by Chat #7).

## 2. Architecture & Module Structure
Follows the 2-Layer Modular Monolith (`com.hyperdata.proms.module.workspace`):

- **Public Contract (`module.workspace.client`)**:
  - `contract/WorkspaceMemberClient.java`: `List<WorkspaceMemberDto> findMembersByIds(Collection<UUID> userIds)`
  - `dto/WorkspaceMemberDto.java`: Java 21 `record` (`id`, `name`, `email`, `avatarUrl`, `role`, `status`)
  - `impl/WorkspaceMemberClientImpl.java`: delegates to `UserClient` (`module.identity.client.contract`)
- **Private Feature (`module.workspace.member`)**:
  - `constant/WorkspaceInvitationStatus.java` (`PENDING`, `ACCEPTED`, `EXPIRED`, `REVOKED`)
  - `constant/WorkspaceRole.java` (`OWNER`, `ADMIN`, `MEMBER`)
  - `entity/WorkspaceInvitation.java`: `@Getter`, `@Setter`, `@NoArgsConstructor`, `@AllArgsConstructor(access = AccessLevel.PROTECTED)`, `@UuidGenerator(style = UuidGenerator.Style.VERSION_7)`, `@PrePersist`/`@PreUpdate`
  - `repository/WorkspaceInvitationRepository.java`: Level 2 `@Query` JPQL (Java Text Blocks)
  - `dto/`: `DirectoryMemberResponse`, `InviteMemberRequest` (YAVI), `WorkspaceInvitationResponse` (Java 21 `record`)
  - `mapper/WorkspaceInvitationMapper.java`: MapStruct (`componentModel = "spring"`, `unmappedTargetPolicy = ReportingPolicy.IGNORE`)
  - `service/WorkspaceMemberService.java`: directory search via `UserClient`, invitation creation with admin/owner authorization, `Messages.get(...)`
  - `controller/DirectoryMemberController.java` & `controller/WorkspaceMemberController.java`: OpenAPI `@Tag`, `@Operation`, `@ApiResponses`, `@Schema`

## 3. Database & Liquibase
- Table `workspace_invitations`:
  - `id` (UUIDv7 PK), `tenant_id` (UUID NOT NULL), `email` (VARCHAR NOT NULL), `role` (VARCHAR NOT NULL), `status` (VARCHAR NOT NULL), `invited_by` (UUID NOT NULL), `expires_at` (TIMESTAMPTZ NOT NULL), `created_at`, `updated_at`, `deleted_at`.
  - PostgreSQL RLS enabled with `tenant_id = current_setting('app.tenant_id')::uuid`.

## 4. API Endpoints
- `GET /api/v1/directory/members?q=...&page=...&size=...` -> `200 OK` (`RestResponse<PageResponse<DirectoryMemberResponse>>`)
- `POST /api/v1/workspace/members` -> `201 Created` (`RestResponse<WorkspaceInvitationResponse>`), `403 Forbidden` if non-admin/owner.

## 5. Verification
- Unit & `standaloneSetup` controller tests with BDD `@DisplayName`
- `./mvnw test -Dtest="com.hyperdata.proms.module.workspace.member.*Test"`
- `./mvnw spotless:check` and `./mvnw test -Dtest="*ArchitectureTest*"`
