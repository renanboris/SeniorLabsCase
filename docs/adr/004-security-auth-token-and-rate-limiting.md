# ADR 004 — Segurança da Integração Senior X, Gestão de Token e Rate Limiting

## Status
Aceito

## Contexto
A API externa da Senior exige autenticação via `loginWithKey` (`accessKey`, `secret`, `tenantName`) e envio de `Authorization: Bearer <access_token>` para `iassist/api/latest/completions`. Credenciais nunca podem vazar no frontend nem no Git, e deploys públicos (VPS) precisam de proteção contra abuso de cota.

## Decisão
1. **Proxy estrito via Backend:** O frontend nunca conhece URLs internas, `accessKey`, `secret` ou `access_token` da Senior X.
2. **Zero secrets no repositório:** `.env` bloqueado no `.gitignore`; `.env.example` contém exclusivamente placeholders.
3. **SeniorAuthTokenManager thread-safe:** Faz o parse correto do campo string serializado `jsonToken` retornado pelo Bridge Senior X, mantém cache em memória com renovação preventiva (5 min antes da expiração) e invalida/renova automaticamente em caso de resposta `401 Unauthorized`.
4. **Decodificação explícita UTF-8:** Leitura da resposta bruta em `byte[]` decodificada como `StandardCharsets.UTF_8`, prevenindo corrupção de acentuação em `pt-BR` quando o gateway omite `charset=utf-8`.
5. **Rate Limiting por IP (Bucket4j):** Aplicado nos endpoints de geração de IA (`POST /api/v1/ai/jobs/*`), expondo `X-Rate-Limit-Remaining` e retornando `429 Too Many Requests` (RFC 7807 `ProblemDetail`) com `Retry-After`.

## Consequências
- **Positivas:** Segurança pronta para produção/demo pública em VPS, resiliência contra rotação/expiração de token e observabilidade com `X-Request-Id`.
- **Trade-off:** Bucket4j em memória atende instância única; para múltiplas réplicas horizontais em Kubernetes, basta trocar o backend do Bucket4j por Redis/PostgreSQL.
