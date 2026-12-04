-- Первоначальная настройка от имени администратора PostgreSQL.
CREATE ROLE shelter_app LOGIN;
CREATE DATABASE shelter_db OWNER shelter_app;
GRANT CONNECT ON DATABASE shelter_db TO shelter_app;
-- После подключения к shelter_db:
-- GRANT USAGE, CREATE ON SCHEMA public TO shelter_app;
-- Права на таблицы и последовательности нужны для работы приложения,
-- их создаёт Hibernate при первом запуске.
