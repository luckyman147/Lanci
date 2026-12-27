-- Runs once, when the compose volume is first created: marketplace-service gets its own database
-- (architecture v1.3: each service owns its data). Same server in development, separate in production.
CREATE DATABASE marketplace;
