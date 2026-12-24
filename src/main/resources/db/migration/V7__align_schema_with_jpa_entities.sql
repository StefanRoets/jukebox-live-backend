-- Align database schema with JPA entity mappings
-- Add version column for optimistic locking, enforce NOT NULL constraints, and convert INET to VARCHAR

-- Add version column to credit_transactions for optimistic locking
ALTER TABLE credit_transactions ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

-- Enforce NOT NULL on users.credits (all existing records have values)
ALTER TABLE users ALTER COLUMN credits SET NOT NULL;

-- Enforce NOT NULL on parties.host_user_id (all existing records have values)
ALTER TABLE parties ALTER COLUMN host_user_id SET NOT NULL;

-- Convert INET to VARCHAR(45) to match entity String mapping
ALTER TABLE parties ALTER COLUMN party_ip TYPE VARCHAR(45) USING party_ip::text;
ALTER TABLE party_guests ALTER COLUMN joined_ip TYPE VARCHAR(45) USING joined_ip::text;
