-- MindConnect local development bootstrap: one database and one owning role per
-- service (gateway has no database). These passwords are development-only and
-- match the defaults in backend/*/src/main/resources/application.yml.
--
-- This script runs only when the PostgreSQL data volume is initialized fresh.

CREATE ROLE auth_user LOGIN PASSWORD 'auth_password';
CREATE DATABASE auth_db OWNER auth_user;

CREATE ROLE profile_user LOGIN PASSWORD 'profile_password';
CREATE DATABASE profile_db OWNER profile_user;

CREATE ROLE social_user LOGIN PASSWORD 'social_password';
CREATE DATABASE social_db OWNER social_user;

CREATE ROLE media_user LOGIN PASSWORD 'media_password';
CREATE DATABASE media_db OWNER media_user;

CREATE ROLE content_user LOGIN PASSWORD 'content_password';
CREATE DATABASE content_db OWNER content_user;

CREATE ROLE feed_user LOGIN PASSWORD 'feed_password';
CREATE DATABASE feed_db OWNER feed_user;

CREATE ROLE story_user LOGIN PASSWORD 'story_password';
CREATE DATABASE story_db OWNER story_user;

CREATE ROLE messaging_user LOGIN PASSWORD 'messaging_password';
CREATE DATABASE messaging_db OWNER messaging_user;

CREATE ROLE notification_user LOGIN PASSWORD 'notification_password';
CREATE DATABASE notification_db OWNER notification_user;

CREATE ROLE group_user LOGIN PASSWORD 'group_password';
CREATE DATABASE group_db OWNER group_user;
