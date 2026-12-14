# Chat Channel Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Implement `GET /api/v1/chat/channels`, `POST /api/v1/chat/channels`, `POST /api/v1/chat/direct`, and `GET /api/v1/chat/channels/{channelId}/members` (Issue #7).

**Architecture:** New `com.hyperdata.proms.module.chat.channel` feature mapping existing `proms.chat_channels` & `proms.chat_channel_members`, using `WorkspaceMemberClient` + `Lookups` for Anti-N+1 member enrichment.

**Tech Stack:** Java 21, Spring Boot 4.1.x, PostgreSQL 16, YAVI, MapStruct, OpenAPI/Scalar, JUnit 5 + Mockito + MockMvc (`standaloneSetup`).

**Spec:** `docs/superpowers/specs/2026-12-14-chat-channel-design.md`

---

### Task 1: Branch, Constants, Entities & Repositories
- [ ] **Step 1**: Create branch `feat/chat-channel` from `dev`.
- [ ] **Step 2**: Create `ChatChannelScope`, `ChatChannelType`, `ChatChannelMemberRole` in `constant/`.
- [ ] **Step 3**: Create `ChatChannel` (`proms.chat_channels`) and `ChatChannelMember` (`proms.chat_channel_members`) in `entity/`.
- [ ] **Step 4**: Create `ChatChannelRepository` and `ChatChannelMemberRepository` with Level 2 `@Query` JPQL.

### Task 2: DTOs, YAVI Validation, Mapper & Service
- [ ] **Step 1**: Create `ChannelResponse`, `CreateChannelRequest` (YAVI), `CreateDirectChatRequest` (YAVI), `ChannelMemberResponse`.
- [ ] **Step 2**: Create `ChatChannelMapper` (`componentModel = "spring"`, `unmappedTargetPolicy = ReportingPolicy.IGNORE`).
- [ ] **Step 3**: Implement `ChatChannelService` with `WorkspaceMemberClient` + `Lookups` enrichment and HTTP 404 IDOR defense.

### Task 3: Api + Controller & Tests (TDD)
- [ ] **Step 1**: Create `ChatChannelApi` and `ChatChannelController` (`SecurityContextHelper.getRequiredCurrentUser()`).
- [ ] **Step 2**: Create `ChatChannelServiceTest` and `ChatChannelControllerTest` (`standaloneSetup`, BDD `@DisplayName`).
- [ ] **Step 3**: Run `rtk mvn spotless:apply test -Dtest="com.hyperdata.proms.module.chat.channel.*Test,*ArchitectureTest*"`.
