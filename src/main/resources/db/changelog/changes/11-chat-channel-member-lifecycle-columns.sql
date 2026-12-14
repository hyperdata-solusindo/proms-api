--liquibase formatted sql

--changeset proms:11-chat-channel-member-lifecycle-columns
ALTER TABLE proms.chat_channel_members
    ADD COLUMN IF NOT EXISTS last_read_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS hidden_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS cleared_at TIMESTAMPTZ;
