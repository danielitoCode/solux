# Offline Lease Android

## Backend

Migraciones `036_offline_installations.sql` y `037_offline_installation_single_user.sql` registran claves públicas P-256 y fuerzan una cuenta por clave de instalación. Aplicar en orden antes del deploy de la Edge Function.

Generar clave Ed25519 de firma fuera del repositorio:

```bash
openssl genpkey -algorithm Ed25519 -out offline-lease-private.pem
openssl pkey -in offline-lease-private.pem -pubout -out offline-lease-public.pem
openssl pkey -pubin -in offline-lease-public.pem -outform DER | base64 -w0
```

Guardar clave privada únicamente en Supabase Secrets:

```bash
supabase secrets set LEASE_SIGNING_PRIVATE_KEY="$(cat offline-lease-private.pem)" LEASE_SIGNING_KID=solux-lease-1 LEASE_ISSUER="https://PROJECT_REF.supabase.co" OFFLINE_LEASE_SECONDS=604800
supabase functions deploy offline-lease
```

Configurar valor Base64 DER SPKI de la clave pública en `facturador/local.properties`:

```properties
OFFLINE_LEASE_PUBLIC_KEY=BASE64_DER_SPKI
OFFLINE_LEASE_PUBLIC_KEY_ID=solux-lease-1
```

No guardar claves privadas en Git, APK ni `local.properties`. La clave pública puede distribuirse en APK. Rotación: nuevo `kid`, nueva clave pública en app y despliegue coordinado.

## Contrato HTTP

Endpoint: `POST /functions/v1/offline-lease`. Requiere JWT Supabase vigente en `Authorization: Bearer` y `apikey`.

Emisión:

```json
{
  "operation": "issue",
  "public_key_spki": "BASE64URL_DER_SPKI",
  "proof_nonce": "BASE64URL_RANDOM_32_BYTES",
  "proof_signature": "BASE64URL_ECDSA_SHA256_DER"
}
```

Renovación:

```json
{
  "operation": "renew",
  "key_thumbprint": "SHA256_HEX_OF_DER_SPKI",
  "proof_nonce": "BASE64URL_RANDOM_32_BYTES",
  "proof_signature": "BASE64URL_ECDSA_SHA256_DER"
}
```

Respuesta:

```json
{
  "lease": "HEADER.PAYLOAD.ED25519_SIGNATURE",
  "server_time": 1797278400,
  "expires_at": 1797883200,
  "key_thumbprint": "SHA256_HEX_OF_DER_SPKI"
}
```

JWT: `EdDSA`, `kid=solux-lease-1`, `aud=solux-android`, `iss=LEASE_ISSUER`, `sub`, `jti`, `iat`, `nbf`, `exp`, `auth_time`, `installation_key_thumbprint`, `role`, `permissions_version`, `policy_version`, `offline_access`, `offline_scopes`, `permissions`. Duración máxima 7 días. Emisión/renovación exige perfil activo y rol válido. No acepta `device_id`.

Roles/scopes:
- `admin`: sin scopes operativos automáticos.
- `ingeniero`: lectura y edición asignada, mano de obra y cierre.
- `operador`: lectura y actualización de consumibles asignados.

## Android

- `OfflineInstallationKey`: clave ECDSA P-256 no exportable en Android Keystore; prueba de posesión.
- `OfflineLeaseClient.issue/renew`: llama contrato con access token Supabase vigente.
- `OfflineLeaseStore.save`: verifica firma Ed25519, `iss/aud/sub` y huella de instalación; cifra JWT con AES-256-GCM y clave Android Keystore.
- `OfflineLeaseStore.validate(userId)`: valida firma, usuario, huella, `nbf/exp`, reloj monotónico y contador de arranque.
- Reinicio del teléfono, contador no disponible o retroceso de reloj monotónico invalidan validación offline hasta renovar online.
- `clear()` elimina lease y clave de instalación; invocar al cerrar sesión/cambiar usuario, después de resolver cola pendiente.

Los servicios están registrados en Koin. El bootstrap de sesión/AuthRepository todavía no consume el lease; esta entrega aporta contrato, cliente, almacenamiento y verificador, no habilita aún el arranque offline completo. Backend/RLS conserva autoridad al sincronizar mutaciones.


## Integración de sesión y sincronización

- Login online: carga perfil y grants; emite lease best-effort y guarda snapshot cifrado de usuario.
- Bootstrap: intenta perfil/grants Supabase. Si falla por red, restaura usuario y permisos incluidos en lease solo si firma, usuario, instalación, boot count y vigencia pasan validación.
- Perfil remoto inexistente/inactivo: invalida lease y caché.
- Renovación: al bootstrap online y antes de sincronizar; si instalación aún no está registrada, intenta emisión idempotente.
- Logout: bloqueado mientras exista cualquier mutación local del usuario (pendiente, fallida, en ejecución, conflicto o rechazada). Tras sincronizar/resolver cola, ejecuta Supabase sign-out y elimina lease y clave de instalación.
- Encolado offline: exige lease vigente, `jobs.read_team` y scopes explícitos del JWT. Engineer: `save_business_estimate` y `save_technical_survey` requieren `jobs.budget.write` + `jobs.forecast.write`; `close_reservation_job` requiere `jobs.close`. Operator: `add_reservation_material` requiere `jobs.consumption.write`. Otros tipos quedan bloqueados offline.
- Levantamiento técnico: Room conserva snapshot por reserva y usuario; cada guardado añade mutación durable con clave idempotente. El editor prioriza caché local al reabrir.
- Previsión: Room conserva mano de obra, consumibles y aportes; snapshots versionados quedan en outbox hasta confirmación remota.
- Sync online: Worker exige perfil activo y recarga grants desde Supabase antes de procesar cola. Cada mutación se ejecuta después con JWT actual y validación RPC/RLS backend; caché y lease nunca autorizan mutación remota. WorkManager usa `APPEND_OR_REPLACE`; Worker reintenta mientras existan mutaciones `PENDING`/`FAILED`, sin abandonar cola tras cinco intentos.
- Fallo de revalidación online: Worker reintenta; no procesa cola con grants antiguos.
