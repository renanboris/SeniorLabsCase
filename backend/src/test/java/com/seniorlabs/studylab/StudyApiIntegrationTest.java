package com.seniorlabs.studylab;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Teste de integracao ponta a ponta contra PostgreSQL 16 real (Testcontainers):
 * valida Flyway migrations, CRUD 1:N e 1:1, busca Full-Text pt-BR com relevancia/tamanho,
 * Grafo de Conhecimento e fluxo assincrono de Job de IA.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class StudyApiIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void registerProps(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void shouldExecuteFullStudyWorkflowSearchAndKnowledgeGraph() throws Exception {
        // 1. Criar disciplina
        String discBody = mockMvc.perform(post("/api/v1/disciplines")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Matemática\",\"description\":\"Cálculo e Funções\",\"colorHex\":\"#0D9488\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String disciplineId = objectMapper.readTree(discBody).get("id").asText();

        // 1b. Unicidade case/accent-insensitive de disciplina ("matematica" conflita com "Matemática")
        mockMvc.perform(post("/api/v1/disciplines")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"matematica\",\"description\":\"Duplicada\"}"))
                .andExpect(status().isConflict());

        // 2. Criar aula
        String lessonBody = mockMvc.perform(post("/api/v1/lessons")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"disciplineId\":\"" + disciplineId + "\",\"title\":\"Aula 03 — Funções\",\"lessonOrder\":3}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String lessonId = objectMapper.readTree(lessonBody).get("id").asText();

        // 3. Criar resumo com tags e conceitos de grafo
        String summaryPayload = """
                {
                  "lessonId": "%s",
                  "title": "Funções Quadráticas e Parábolas",
                  "content": "## Visão Geral\\nEstudo detalhado sobre funções do segundo grau, discriminante e vértice.",
                  "tags": ["funcoes", "matematica"],
                  "sourceType": "MANUAL",
                  "concepts": ["Função Quadrática", "Parábola"],
                  "relations": [{"source": "Função Quadrática", "target": "Parábola", "label": "gera grafico de"}]
                }
                """.formatted(lessonId);

        String createdSummaryBody = mockMvc.perform(post("/api/v1/summaries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(summaryPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tags[0]").value("funcoes"))
                .andReturn().getResponse().getContentAsString();
        String summaryId = objectMapper.readTree(createdSummaryBody).get("id").asText();

        // 4. Regra 1:1 (uma aula so pode ter um resumo sem overwriteExisting=true)
        mockMvc.perform(post("/api/v1/summaries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(summaryPayload))
                .andExpect(status().isConflict());

        // 4b. Edicao manual (sem reenviar concepts/relations) deve preservar conceitos/arestas de IA no Grafo (P0-3)
        mockMvc.perform(put("/api/v1/summaries/" + summaryId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Funções Quadráticas e Parábolas",
                                  "content": "## Visão Geral\\nEstudo detalhado e revisado sobre funções do segundo grau, discriminante e vértice.",
                                  "tags": ["funcoes", "matematica", "revisado"]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tags.length()").value(3));

        // 5. Busca Full-Text pt-BR sem acento ("funcao" encontra "Funções") com intersecao AND de tags
        mockMvc.perform(get("/api/v1/summaries")
                        .param("q", "funcao")
                        .param("disciplineId", disciplineId)
                        .param("tags", "funcoes")
                        .param("tags", "revisado")
                        .param("sortBy", "relevance"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].title").value("Funções Quadráticas e Parábolas"))
                .andExpect(jsonPath("$.items[0].relevanceScore").isNumber());

        // Intersecao AND deve retornar 0 quando incluir uma tag inexistente no resumo
        mockMvc.perform(get("/api/v1/summaries")
                        .param("tags", "funcoes")
                        .param("tags", "tag-inexistente"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(0));

        // 6. Grafo de Conhecimento preserva conceitos e aresta semantica mesmo apos edicao manual
        mockMvc.perform(get("/api/v1/graph"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stats.disciplineCount").value(1))
                .andExpect(jsonPath("$.stats.summaryCount").value(1))
                .andExpect(jsonPath("$.stats.conceptCount").value(org.hamcrest.Matchers.greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.edges[?(@.type == 'SEMANTIC')].label").value(org.hamcrest.Matchers.hasItem("gera grafico de")));

        // 7. Job assincrono de IA (202 Accepted -> polling -> COMPLETED)
        String jobRes = mockMvc.perform(post("/api/v1/ai/jobs/generate-topic")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lessonId\":\"" + lessonId + "\",\"topic\":\"Limites no infinito\",\"depth\":\"OBJETIVO\"}"))
                .andExpect(status().isAccepted())
                .andExpect(header().exists("X-Rate-Limit-Remaining"))
                .andReturn().getResponse().getContentAsString();
        String jobId = objectMapper.readTree(jobRes).get("id").asText();

        String finalStatus = "PENDING";
        for (int i = 0; i < 20; i++) {
            String poll = mockMvc.perform(get("/api/v1/ai/jobs/" + jobId))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            JsonNode node = objectMapper.readTree(poll);
            finalStatus = node.get("status").asText();
            if ("COMPLETED".equals(finalStatus)) {
                assertThat(node.get("resultMarkdown").asText()).contains("Visao Geral");
                assertThat(node.get("suggestedTags").size()).isGreaterThan(0);
                break;
            }
            Thread.sleep(100);
        }
        assertThat(finalStatus).isEqualTo("COMPLETED");

        // 8. Erros nativos do Spring MVC (404/405) nao devem virar 500
        mockMvc.perform(get("/api/v1/rota-inexistente"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("HTTP_404"));
        mockMvc.perform(delete("/api/v1/tags"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("HTTP_405"));
    }
}
