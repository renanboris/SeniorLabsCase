# ADR 001 — Stack Principal e Spring Boot "Cristalino" (JdbcClient + Records + Apache Tika)

## Status
Aceito

## Contexto
O desafio do SeniorLabs permite escolha livre de stack, mas indica **Angular**, **Spring Boot** e **PostgreSQL** como diferenciais estratégicos por espelharem o ecossistema da **Senior X Platform**. Ao mesmo tempo, o prazo de 4 dias exige código limpo, transparente e fácil de manter e defender tecnicamente.

## Decisão
Adotamos os três diferenciais oficiais com foco em simplicidade explícita:
1. **Java 21 + Spring Boot 3.4** com `record` imutáveis para DTOs, `RestClient` síncrono fluente e `JEP 444 Virtual Threads`.
2. **Spring `JdbcClient` + Flyway** no lugar de JPA/Hibernate: nosso domínio utiliza recursos nativos avançados do PostgreSQL (`tsvector`, `pt_unaccent`, `ts_rank_cd`, `ts_headline`, `pg_trgm` e consultas de grafo). SQL explícito elimina problemas de `N+1`, *lazy loading* e abstrações opacas.
3. **Apache Tika** unificado para extração de texto e validação real de MIME (*magic bytes*) em PDF, DOCX e TXT.
4. **Angular 19** com Standalone Components, Signals e Angular CDK A11y (sem `NgModules`).

## Consequências
- **Positivas:** Zero boilerplate, desempenho previsível no banco, compatibilidade direta com a cultura de engenharia da Senior e total domínio do código em revisão técnica.
- **Trade-off:** Migrations SQL e queries são mantidas manualmente (mitigado por Flyway versionado e testes de integração contra PostgreSQL real via Testcontainers).
