# Design Spec: Chat Messaging CRUD & Pinning (Issue #9)

**Date**: 2026-12-14  
**Issue**: #9 (`[Chat:Message] Messaging CRUD & Pinning`)  
**Epic**: #6 (`[Chat:Epic] Implementasi Backend API Fitur Chat`)  
**Module**: `com.hyperdata.proms.module.chat.message`  
**Database**: Existing `proms.chat_messages` table (no new Liquibase changelog required)

---

## 1. Overview & Scope

Implements core messaging CRUD and pinning endpoints for chat channels:
- `API-35`: `GET /api/v1/chat/channels/{channelId}/messages` — Cursor-based paginated messages (`before`, `after`, `limit`), respecting user's `cleared_at` timestamp and excluding soft-deleted messages (`deletedAt IS NULL`).
- `API-36`: `POST /api/v1/chat/channels/{channelId}/messages` — Send message (text, optional `parentId` reply, optional `files` jsonb, optional `taskId`).
- `API-38`: `PATCH /api/v1/chat/messages/{messageId}` — Edit message text (original sender only; sets `edited_at`).
- `API-39`: `DELETE /api/v1/chat/messages/{messageId}` — Soft-delete message (original sender only; sets `deleted_at`).
- `API-40`: `POST /api/v1/chat/messages/{messageId}/pin` — Toggle pin/unpin message in channel (any channel member; updates `is_pinned`, `pinned_at`, `pinned_by`).

Out of scope: Forward & reactions (#10), file upload (#11).

---

## 2. Architecture & Module Boundaries

- **Package**: `com.hyperdata.proms.module.chat.message`
  - `controller/ChatMessageController.java`
  - `service/ChatMessageService.java`
  - `repository/ChatMessageRepository.java`
  - `entity/ChatMessage.java`
  - `mapper/ChatMessageMapper.java`
  - `dto/` (`SendMessageRequest`, `EditMessageRequest`, `ChatMessageResponse`, `ChatMessagePageResponse`, `MessageSenderResponse`, `MessageReplyResponse`)
  - `constant/ChatMessageConstants.java` (default/max limit, error/message keys)
- **Inter-Module / Cross-Feature Contracts**:
  - `chat.channel` -> `ChatChannelClient`:
    - Verify user is an active member of `channelId` (returns `404` if channel not found / cross-tenant / not a member, or `403` if applicable).
    - Retrieve `cleared_at` for `(channelId, userId)` to filter out messages created before `cleared_at`.
  - `identity.user` -> `UserClient`:
    - Batch lookup sender (`userId`) and `pinnedBy` via Golden Stack `Lookups` (`extractIds` -> `UserClient.findByIds` -> `toMap`).

---

## 3. Data Model (`proms.chat_messages`)

Maps directly to existing `proms.chat_messages` table:
- `id` (`UUID`, `@UuidGenerator(style = UuidGenerator.Style.VERSION_7)`)
- `tenantId` (`UUID`, `tenant_id`)
- `channelId` (`UUID`, `channel_id`)
- `userId` (`UUID`, `user_id`)
- `parentId` (`UUID`, `parent_id`, nullable)
- `text` (`String`, `text`, not null)
- `files` (`List<Map<String, Object>>` or `JsonNode` / `String` jsonb, default `[]`)
- `isPinned` (`boolean`, `is_pinned`, default `false`)
- `pinnedAt` (`OffsetDateTime`, `pinned_at`)
- `pinnedBy` (`UUID`, `pinned_by`)
- `taskId` (`UUID`, `task_id`)
- `editedAt` (`OffsetDateTime`, `edited_at`)
- `deletedAt` (`OffsetDateTime`, `deleted_at`)
- `createdAt`, `updatedAt` (`OffsetDateTime`, `@PrePersist`/`@PreUpdate`)

Entity uses `@Getter`, `@Setter`, `@NoArgsConstructor`, `@AllArgsConstructor(access = AccessLevel.PROTECTED)` (no `@Data`).

---

## 4. API & Query Standards

- **Pagination (`API-35`)**: Cursor-based (`before` UUID, `after` UUID, `limit` int default 50, max 100).
- **JPA Queries**: Level 2 `@Query` JPQL with Java Text Blocks `"""..."""` and Ubiquitous Language method names (e.g., `findActiveMessagesByChannelId`, `findActiveMessageById`). No `DeletedAtIsNull` or `OrderBy` in derived method names.
- **Validation**: YAVI `Validator<T>` in request DTOs (`SendMessageRequest`, `EditMessageRequest`).
- **Messages & Constants**: Zero magic strings; all user-facing messages via `Messages.get(...)`.
- **Security & Multi-tenancy**: PostgreSQL RLS + `404` IDOR disguise for cross-tenant/non-existent resources; `403` when non-sender attempts `PATCH` or `DELETE`.
- **OpenAPI**: `@Tag`, `@Operation`, `@ApiResponses`, `@Schema` with realistic examples.

---

## 5. Testing Strategy

- **Unit Tests (`ChatMessageServiceTest`)**: JUnit 5 + Mockito, BDD `@DisplayName`, covering send, list (cursor + `cleared_at`), edit (sender vs non-sender `403`), soft-delete (sender vs non-sender `403`), pin toggle, and IDOR `404`.
- **Controller Tests (`ChatMessageControllerTest`)**: `MockMvcBuilders.standaloneSetup` (fast, no `@WebMvcTest`), BDD `@DisplayName`.
- **Quality Gates**: `./mvnw spotless:check`, `./mvnw test -Dtest="*ArchitectureTest*"`, `./mvnw test -Dtest="com.hyperdata.proms.module.chat.message.*Test"`.
