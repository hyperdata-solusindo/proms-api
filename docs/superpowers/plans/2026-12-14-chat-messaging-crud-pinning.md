# Implementation Plan: Chat Messaging CRUD & Pinning (Issue #9)

> **Spec**: [2026-12-14-chat-messaging-crud-pinning-design.md](file:///home/kholifan/Projects/Java/proms-api/docs/superpowers/specs/2026-12-14-chat-messaging-crud-pinning-design.md)  
> **Branch**: `feat/chat-messaging-crud-pinning` (from `dev`)  
> **Module**: `com.hyperdata.proms.module.chat.message`

---

## Task 1: Branch Setup & Constants
- Create branch `feat/chat-messaging-crud-pinning` from `dev`.
- Create `ChatMessageConstants.java` in `module/chat/message/constant/` (default limit `50`, max limit `100`, message keys).
- Add required i18n keys to `messages.properties` (and `messages_id.properties` if present).

## Task 2: `ChatMessage` Entity & `ChatMessageRepository`
- Create `ChatMessage.java` in `module/chat/message/entity/` mapping to `proms.chat_messages` (`@Getter`, `@Setter`, `@NoArgsConstructor`, `@AllArgsConstructor(access = AccessLevel.PROTECTED)`, `@UuidGenerator(style = UuidGenerator.Style.VERSION_7)`, `@PrePersist`/`@PreUpdate`).
- Create `ChatMessageRepository.java` with Level 2 `@Query` JPQL (Java Text Blocks):
  - `findActiveMessageById(UUID id)`
  - `findActiveMessagesByChannelId(...)` (cursor `before`/`after` + `clearedAt` filter, `deletedAt IS NULL`).

## Task 3: DTOs, YAVI Validation & MapStruct Mapper
- Create Java 21 `record` DTOs in `module/chat/message/dto/`:
  - `SendMessageRequest` (YAVI validator: `text` not blank, optional `parentId`, `files`, `taskId`)
  - `EditMessageRequest` (YAVI validator: `text` not blank)
  - `ChatMessageResponse`, `ChatMessagePageResponse`, `MessageSenderResponse`, `MessageReplyResponse`
  - Add `@Schema` with realistic examples.
- Create `ChatMessageMapper.java` (`componentModel = SPRING`, `unmappedTargetPolicy = IGNORE`).

## Task 4: `ChatChannelClient` Extension (if needed) & `ChatMessageService`
- Ensure `ChatChannelClient` exposes membership check & `cleared_at` lookup for `(channelId, userId)`.
- Implement `ChatMessageService.java` in `module/chat/message/service/`:
  - `listMessages` (verify membership, cursor pagination, `cleared_at` filter, Golden Stack `Lookups` for `UserClient` enrichment)
  - `sendMessage` (verify membership, validate `parentId` if present, persist)
  - `editMessage` (verify sender == currentUserId else `403`, update `text` & `editedAt`)
  - `deleteMessage` (verify sender == currentUserId else `403`, set `deletedAt`)
  - `togglePinMessage` (verify membership, toggle `isPinned`, set/clear `pinnedAt` & `pinnedBy`)

## Task 5: `ChatMessageController` & OpenAPI
- Implement `ChatMessageController.java` with `@Tag`, `@Operation`, `@ApiResponses`:
  - `GET /api/v1/chat/channels/{channelId}/messages`
  - `POST /api/v1/chat/channels/{channelId}/messages`
  - `PATCH /api/v1/chat/messages/{messageId}`
  - `DELETE /api/v1/chat/messages/{messageId}`
  - `POST /api/v1/chat/messages/{messageId}/pin`

## Task 6: Unit & Controller Tests + Quality Gates
- Write `ChatMessageServiceTest.java` (BDD `@DisplayName`, Mockito).
- Write `ChatMessageControllerTest.java` (`MockMvcBuilders.standaloneSetup`, BDD `@DisplayName`).
- Run targeted tests, Spotless, and ArchUnit:
  - `./mvnw test -Dtest="com.hyperdata.proms.module.chat.message.*Test"`
  - `./mvnw test -Dtest="*ArchitectureTest*"`
  - `./mvnw spotless:apply`
  - `./mvnw clean verify`
