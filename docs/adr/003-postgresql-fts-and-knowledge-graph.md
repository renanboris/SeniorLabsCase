# ADR 003 — PostgreSQL Full-Text Search em Português e Grafo de Conhecimento Unificado

## Status
Aceito

## Contexto
O case exige busca por texto completo (títulos e conteúdo), filtros por disciplina/aula/tags e ordenação por **data**, **relevância** e **tamanho**. Além disso, resumos isolados em hierarquias lineares escondem conexões conceituais entre aulas e disciplinas.

## Decisão
Concentramos persistência transacional, busca avançada e grafo semântico em uma **única instância PostgreSQL 16**:
1. **Busca Full-Text Nativa (`V2__full_text_search_ptbr.sql`):**
   - Configuração `pt_unaccent` combinando `unaccent` + `portuguese_stem` (ex.: buscar `"funcao"` encontra `"Funções"`).
   - Coluna `search_vector` (`tsvector`) com índice **GIN** e pesos diferenciados: `A` título, `B` tags, `C` conteúdo — atualizada automaticamente via *triggers*.
   - Complemento fuzzy por trigramas (`pg_trgm` com função wrapper `immutable_unaccent`) para tolerar erros de digitação.
   - Relevância calculada por `ts_rank_cd` + similaridade de título; destaque de trechos via `ts_headline`; tamanho indexado via `char_count`.
2. **Grafo de Conhecimento de Estudos (`V3__knowledge_graph.sql`):**
   - Tabelas `concepts`, `summary_concepts` e `concept_edges` armazenam entidades e relações semânticas extraídas pela IA (além de tags compartilhadas de resumos manuais), expostas em `GET /api/v1/graph`.

## Consequências
- **Positivas:** Zero infraestrutura adicional (sem clusters Elasticsearch ou Neo4j), latência sub-milissegundo, consistência transacional ACID e execução universal em um único `docker compose up`.
- **Trade-off:** Em escala de milhões de documentos com busca vetorial densa, a evolução natural seria habilitar `pgvector` ou extrair um serviço dedicado de busca — sem alterar os contratos REST atuais.
