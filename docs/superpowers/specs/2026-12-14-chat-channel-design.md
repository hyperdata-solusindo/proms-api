# Design Spec: Chat Channel Management, Direct Chat & Membership (Issue #7)

**Date**: 2026-12-14
**Issue**: [#7](https://github.com/hyperdata-solusindo/proms-api/issues/7) — `[Chat:Channel] Channel Management, Direct Chat & Membership`
**Epic**: [#6](https://github.com/hyperdata-solusindo/proms-api/issues/6)

## 1. Overview
Implements `GET /api/v1/chat/channels`, `POST /api/v1/chat/channels`, `POST /api/v1/chat/direct`, and `GET /api/v1/chat/channels/{channelId}/members` in `com.hyperdata.proms.module.chat.channel`, reusing existing `proms.chat_channels` and `proms.chat_channel_members` tables.

## 2. Architecture & Module Structure
- **Constants (`constant/`)**: `ChatChannelScope` (`workspace`, `board`), `ChatChannelType` (`public`, `private`, `direct_message`), `ChatChannelMemberRole` (`creator`, `admin`, `member`).
- **Entities (`entity/`)**: `ChatChannel` (`proms.chat_channels`), `ChatChannelMember` (`proms.chat_channel_members`) with UUIDv7 and `@PrePersist`/`@PreUpdate`.
- **Repositories (`repository/`)**: Level 2 `@Query` JPQL (Java Text Blocks) for active channels, DM lookup, and membership checks.
- **DTOs (`dto/`)**: `ChannelResponse`, `CreateChannelRequest` (YAVI), `CreateDirectChatRequest` (YAVI), `ChannelMemberResponse` (Java 21 `record`).
- **Mapper (`mapper/`)**: `ChatChannelMapper` (MapStruct).
- **Service (`service/`)**: `ChatChannelService` using `WorkspaceMemberClient` + `Lookups` for Anti-N+1 enrichment, `ResourceNotFoundException` (HTTP 404) for IDOR defense.
- **Controller (`controller/`)**: `ChatChannelApi` + `ChatChannelController`.

## 3. Verification
- `ChatChannelServiceTest` & `ChatChannelControllerTest` (`standaloneSetup`, BDD `@DisplayName`).
- `./mvnw spotless:apply test -Dtest="com.hyperdata.proms.module.chat.channel.*Test,*ArchitectureTest*"`.
