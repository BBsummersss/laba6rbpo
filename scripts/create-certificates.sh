#!/usr/bin/env bash
set -euo pipefail

# Создание двух сертификатов для учебного HTTPS-сервера:
# собственного промежуточного CA и сертификата localhost.

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
LOCAL_DIR="$PROJECT_DIR/tls-local"
ROOT_CERT="$PROJECT_DIR/certs-public/course-root-ca.crt"
COURSE_STORE="$LOCAL_DIR/course-issuing-ca.p12"
STUDENT_ID="${1:-}"

if [[ ! "$STUDENT_ID" =~ ^[0-9]{3,}$ ]]; then
    echo "Укажи полный номер студенческого билета: ./scripts/create-certificates.sh НОМЕР" >&2
    exit 1
fi

for program in keytool openssl; do
    if ! command -v "$program" >/dev/null 2>&1; then
        echo "Не найдена команда $program. Нужны JDK 21 и OpenSSL." >&2
        exit 1
    fi
done

mkdir -p "$LOCAL_DIR"
chmod 700 "$LOCAL_DIR"

if [[ ! -f "$COURSE_STORE" ]]; then
    echo "Сначала скопируй выданный course-issuing-ca.p12 в $LOCAL_DIR" >&2
    exit 1
fi

if [[ -f "$LOCAL_DIR/server.p12" || -f "$LOCAL_DIR/student-ca.p12" ]]; then
    echo "Сертификаты уже существуют. Старые файлы автоматически не перезаписываю." >&2
    echo "Если хочешь выпустить новые, сначала сохрани нужные данные и удали их из tls-local." >&2
    exit 1
fi

if [[ -z "${COURSE_CA_PASSWORD:-}" ]]; then
    read -r -s -p "Пароль выданного course-issuing-ca.p12: " COURSE_CA_PASSWORD
    echo
fi
export COURSE_CA_PASSWORD

# Проверяем пароль и наличие нужного ключа.
keytool -list -alias courseca -storetype PKCS12 \
    -keystore "$COURSE_STORE" -storepass:env COURSE_CA_PASSWORD >/dev/null

export TLS_KEYSTORE_PASSWORD="$(openssl rand -hex 24)"
WORK_DIR="$(mktemp -d)"
trap 'rm -rf "$WORK_DIR"' EXIT

# Получаем публичный сертификат преподавательского промежуточного CA.
keytool -exportcert -rfc -alias courseca -storetype PKCS12 \
    -keystore "$COURSE_STORE" -storepass:env COURSE_CA_PASSWORD \
    -file "$WORK_DIR/course-issuing-ca.crt" >/dev/null

# Создаём отдельную пару ключей для своего промежуточного CA.
keytool -genkeypair -alias studentca -keyalg RSA -keysize 3072 \
    -dname "CN=Student ${STUDENT_ID} CA, OU=Students, O=RBPO, C=RU" \
    -validity 30 -ext 'BC=ca:true,pathlen:0' \
    -ext 'KU=keyCertSign,cRLSign' -storetype PKCS12 \
    -keystore "$LOCAL_DIR/student-ca.p12" \
    -storepass:env TLS_KEYSTORE_PASSWORD -keypass:env TLS_KEYSTORE_PASSWORD >/dev/null

keytool -certreq -alias studentca \
    -keystore "$LOCAL_DIR/student-ca.p12" \
    -storepass:env TLS_KEYSTORE_PASSWORD \
    -file "$WORK_DIR/student-ca.csr" >/dev/null

# Преподавательский Issuing CA подписывает наш промежуточный CA.
keytool -gencert -rfc -alias courseca -storetype PKCS12 \
    -keystore "$COURSE_STORE" -storepass:env COURSE_CA_PASSWORD \
    -keypass:env COURSE_CA_PASSWORD -infile "$WORK_DIR/student-ca.csr" \
    -outfile "$WORK_DIR/student-ca.crt" -validity 30 \
    -ext 'BC=ca:true,pathlen:0' -ext 'KU=keyCertSign,cRLSign' >/dev/null

# Добавляем полную цепочку в хранилище промежуточного CA.
for item in "courserootca:$ROOT_CERT" "courseca:$WORK_DIR/course-issuing-ca.crt"; do
    alias_name="${item%%:*}"
    cert_path="${item#*:}"
    keytool -importcert -noprompt -alias "$alias_name" -file "$cert_path" \
        -keystore "$LOCAL_DIR/student-ca.p12" \
        -storepass:env TLS_KEYSTORE_PASSWORD >/dev/null
 done

keytool -importcert -noprompt -alias studentca -file "$WORK_DIR/student-ca.crt" \
    -keystore "$LOCAL_DIR/student-ca.p12" \
    -storepass:env TLS_KEYSTORE_PASSWORD >/dev/null

# Генерируем собственную пару ключей HTTPS-сервера.
keytool -genkeypair -alias shelter-server -keyalg RSA -keysize 3072 \
    -dname "CN=localhost, OU=Student-${STUDENT_ID}, O=RBPO, C=RU" \
    -validity 30 -ext 'SAN=dns:localhost,ip:127.0.0.1' \
    -ext 'KU=digitalSignature,keyEncipherment' -ext 'EKU=serverAuth' \
    -storetype PKCS12 -keystore "$LOCAL_DIR/server.p12" \
    -storepass:env TLS_KEYSTORE_PASSWORD -keypass:env TLS_KEYSTORE_PASSWORD >/dev/null

keytool -certreq -alias shelter-server -keystore "$LOCAL_DIR/server.p12" \
    -storepass:env TLS_KEYSTORE_PASSWORD \
    -ext 'SAN=dns:localhost,ip:127.0.0.1' \
    -file "$WORK_DIR/server.csr" >/dev/null

# Наш CA подписывает сертификат сервера, разрешённый только для TLS-сервера.
keytool -gencert -rfc -alias studentca \
    -keystore "$LOCAL_DIR/student-ca.p12" \
    -storepass:env TLS_KEYSTORE_PASSWORD -keypass:env TLS_KEYSTORE_PASSWORD \
    -infile "$WORK_DIR/server.csr" -outfile "$WORK_DIR/server.crt" \
    -validity 30 -ext 'BC=ca:false' \
    -ext 'KU=digitalSignature,keyEncipherment' \
    -ext 'EKU=serverAuth' \
    -ext 'SAN=dns:localhost,ip:127.0.0.1' >/dev/null

for item in "courserootca:$ROOT_CERT" \
            "courseca:$WORK_DIR/course-issuing-ca.crt" \
            "studentca:$WORK_DIR/student-ca.crt"; do
    alias_name="${item%%:*}"
    cert_path="${item#*:}"
    keytool -importcert -noprompt -alias "$alias_name" -file "$cert_path" \
        -keystore "$LOCAL_DIR/server.p12" \
        -storepass:env TLS_KEYSTORE_PASSWORD >/dev/null
 done

keytool -importcert -noprompt -alias shelter-server -file "$WORK_DIR/server.crt" \
    -keystore "$LOCAL_DIR/server.p12" \
    -storepass:env TLS_KEYSTORE_PASSWORD >/dev/null

# Проверяем подписи по цепочке: Root -> Issuing -> Student -> Server.
cat "$WORK_DIR/student-ca.crt" "$WORK_DIR/course-issuing-ca.crt" > "$WORK_DIR/intermediates.pem"
openssl verify -CAfile "$ROOT_CERT" -untrusted "$WORK_DIR/intermediates.pem" \
    "$WORK_DIR/server.crt"

# В папке tls-local можно хранить секреты: она исключена из Git.
# Spring Boot подхватывает этот файл через spring.config.import.
printf 'TLS_KEYSTORE_PASSWORD=%s\n' "$TLS_KEYSTORE_PASSWORD" \
    > "$LOCAL_DIR/ssl.properties"
chmod 600 "$LOCAL_DIR/ssl.properties"

# Публичные сертификаты и цепочка для проверки браузером и curl.
cp "$WORK_DIR/student-ca.crt" "$LOCAL_DIR/student-ca.crt"
cp "$WORK_DIR/server.crt" "$LOCAL_DIR/server.crt"
cp "$WORK_DIR/course-issuing-ca.crt" "$LOCAL_DIR/course-issuing-ca.crt"
cat "$WORK_DIR/server.crt" "$WORK_DIR/student-ca.crt" \
    "$WORK_DIR/course-issuing-ca.crt" > "$LOCAL_DIR/fullchain.pem"

printf '\nГотово. Сертификаты созданы для номера %s.\n' "$STUDENT_ID"
printf 'Сервер: https://localhost:8443\n'
printf 'Закрытые ключи и пароли находятся только в tls-local (папка исключена из Git).\n'
printf 'Проверка: openssl verify -CAfile certs-public/course-root-ca.crt -untrusted tls-local/fullchain.pem tls-local/server.crt\n'
