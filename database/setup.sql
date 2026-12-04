CREATE ROLE shelter_app LOGIN;

CREATE DATABASE shelter_db OWNER shelter_app;

GRANT CONNECT ON DATABASE shelter_db TO shelter_app;
