package com.seniorlabs.studylab.config;

import com.seniorlabs.studylab.study.StudyRepository;
import com.seniorlabs.studylab.study.StudyService;
import com.seniorlabs.studylab.study.dto.DisciplineDtos.DisciplineRequest;
import com.seniorlabs.studylab.study.dto.LessonDtos.LessonRequest;
import com.seniorlabs.studylab.study.dto.SummaryDtos.ConceptRelationInput;
import com.seniorlabs.studylab.study.dto.SummaryDtos.SummaryUpsertRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

/**
 * Popula dados demonstrativos realistas apenas quando o banco esta vazio e `app.seed-demo-data=true`.
 * Permite que avaliadores explorem a busca Full-Text, tags e o Grafo de Conhecimento imediatamente.
 */
@Component
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final AppProperties properties;
    private final StudyRepository studyRepository;
    private final StudyService studyService;

    public DemoDataSeeder(AppProperties properties, StudyRepository studyRepository, StudyService studyService) {
        this.properties = properties;
        this.studyRepository = studyRepository;
        this.studyService = studyService;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.seedDemoData() || studyRepository.countDisciplines() > 0) {
            return;
        }

        log.info("Banco vazio detectado: populando espaco de estudo demonstrativo (Resume AI)...");

        var math = studyService.createDiscipline(new DisciplineRequest(
                "Matemática",
                "Fundamentos de funções, cálculo diferencial e modelagem quantitativa.",
                "#0D9488"
        ));
        var softEng = studyService.createDiscipline(new DisciplineRequest(
                "Engenharia de Software",
                "Arquitetura limpa, APIs resilientes, bancos relacionais e testes automatizados.",
                "#2563EB"
        ));
        var ai = studyService.createDiscipline(new DisciplineRequest(
                "Inteligência Artificial Aplicada",
                "LLMs, Engenharia de Prompts, Map-Reduce, RAG e Grafos de Conhecimento.",
                "#7C3AED"
        ));

        var mathL1 = studyService.createLesson(new LessonRequest(
                math.id(), "Aula 01 — Funções do 1º e 2º Grau", 1, LocalDate.now().minusDays(9)
        ));
        var mathL2 = studyService.createLesson(new LessonRequest(
                math.id(), "Aula 02 — Limites e Taxa de Variação", 2, LocalDate.now().minusDays(6)
        ));
        var mathL3 = studyService.createLesson(new LessonRequest(
                math.id(), "Aula 03 — Derivadas e Otimização", 3, LocalDate.now().minusDays(2)
        ));

        var engL1 = studyService.createLesson(new LessonRequest(
                softEng.id(), "Aula 01 — Arquitetura Hexagonal e Ports & Adapters", 1, LocalDate.now().minusDays(7)
        ));
        var engL2 = studyService.createLesson(new LessonRequest(
                softEng.id(), "Aula 02 — PostgreSQL Full-Text Search e Índices GIN", 2, LocalDate.now().minusDays(4)
        ));

        var aiL1 = studyService.createLesson(new LessonRequest(
                ai.id(), "Aula 01 — Sumarização de Documentos Longos com Map-Reduce", 1, LocalDate.now().minusDays(3)
        ));
        var aiL2 = studyService.createLesson(new LessonRequest(
                ai.id(), "Aula 02 — Grafos de Conhecimento e Recuperação Estruturada", 2, LocalDate.now().minusDays(1)
        ));

        studyService.createOrReplaceSummary(new SummaryUpsertRequest(
                mathL1.id(),
                "Funções Lineares, Quadráticas e Interpretação Gráfica",
                """
                ## Visão Geral
                Uma **função** estabelece uma regra determinística que associa cada elemento do domínio a exatamente um elemento do contradomínio. Funções polinomiais de 1º e 2º grau são a base da modelagem matemática e da otimização em algoritmos de aprendizado de máquina.

                ## Conceitos-Chave
                - **Função Afim (`f(x) = ax + b`):** Representada por uma reta com taxa de variação constante `a`.
                - **Função Quadrática (`f(x) = ax² + bx + c`):** Forma uma parábola com concavidade definida pelo sinal de `a` e vértice em `x_v = -b / (2a)`.
                - **Raízes e Discriminante (`Δ = b² - 4ac`):** Determinam as interseções da parábola com o eixo horizontal.

                ## Pontos de Atenção e Exemplos
                - Em problemas de otimização de custos, o vértice da parábola indica diretamente o ponto de mínimo ou máximo global.
                - Domínio e imagem precisam sempre respeitar as restrições físicas do problema modelado.

                ## Checklist de Revisão
                - [ ] Consigo encontrar o vértice e o eixo de simetria sem decorar fórmulas isoladas?
                - [ ] Sei interpretar o sinal de `Δ` no esboço gráfico?
                """,
                List.of("funcoes", "matematica", "otimizacao", "graficos"),
                "TOPIC_AI",
                null,
                320,
                290,
                "gpt-4o-mini",
                true,
                List.of("Função Quadrática", "Taxa de Variação", "Otimização"),
                List.of(
                        new ConceptRelationInput("Função Quadrática", "Otimização", "permite encontrar extremos em"),
                        new ConceptRelationInput("Taxa de Variação", "Função Quadrática", "caracteriza comportamento de")
                )
        ));

        studyService.createOrReplaceSummary(new SummaryUpsertRequest(
                mathL3.id(),
                "Derivadas, Gradiente e Minimização de Erro",
                """
                ## Visão Geral
                A **derivada** mede a taxa de variação instantânea de uma função em um ponto. Na prática computacional, derivadas parciais formam o **vetor gradiente**, motor central do treinamento de redes neurais e modelos de IA.

                ## Conceitos-Chave
                - **Definição por Limite:** `f'(x) = lim (h -> 0) [f(x + h) - f(x)] / h`.
                - **Regra da Cadeia:** Fundamental para calcular derivadas de funções compostas (base do *Backpropagation*).
                - **Descida do Gradiente:** Atualiza parâmetros iterativamente na direção oposta ao gradiente para minimizar a função de perda.

                ## Checklist de Revisão
                - [ ] Compreendo a relação geométrica entre derivada e reta tangente?
                - [ ] Sei conectar a Regra da Cadeia ao ajuste de pesos em LLMs?
                """,
                List.of("derivadas", "otimizacao", "calculo", "ia-generativa"),
                "MANUAL",
                null,
                null,
                null,
                null,
                true,
                List.of("Derivada", "Otimização", "Taxa de Variação", "LLMs"),
                List.of(
                        new ConceptRelationInput("Taxa de Variação", "Derivada", "generaliza-se como"),
                        new ConceptRelationInput("Derivada", "Otimização", "guia convergencia em"),
                        new ConceptRelationInput("Otimização", "LLMs", "treina parametros de")
                )
        ));

        studyService.createOrReplaceSummary(new SummaryUpsertRequest(
                engL2.id(),
                "Busca Full-Text Nativa no PostgreSQL com Índices GIN",
                """
                ## Visão Geral
                O **PostgreSQL** oferece um motor completo de busca textual (*Full-Text Search*) sem depender de clusters externos. Combinando `tsvector`, dicionário `portuguese`, extensão `unaccent` e índices **GIN**, é possível entregar buscas semânticas lexicais com ordenação matemática por relevância (`ts_rank_cd`).

                ## Conceitos-Chave
                - **Stemming em Português:** Reduz palavras ao radical (`funções`, `função` -> `func`).
                - **Pesos por Campo (`setweight`):** Prioriza correspondências no título (`A`) e tags (`B`) sobre o corpo (`C`).
                - **Trigramas (`pg_trgm`):** Complementa o FTS com tolerância a erros de digitação.

                ## Pontos de Atenção e Exemplos
                - Mantenha a coluna `search_vector` pré-computada via *trigger* para evitar recalcular `to_tsvector` em tempo de leitura.
                - Use funções `IMMUTABLE` em índices funcionais com `unaccent`.
                """,
                List.of("postgresql", "full-text-search", "arquitetura", "performance"),
                "FILE_AI",
                "guia-postgres-fts.pdf",
                1480,
                340,
                "gpt-4o-mini",
                true,
                List.of("PostgreSQL", "Full-Text Search", "Índice GIN", "Arquitetura Limpa"),
                List.of(
                        new ConceptRelationInput("PostgreSQL", "Full-Text Search", "implementa nativamente"),
                        new ConceptRelationInput("Índice GIN", "Full-Text Search", "acelera consultas de")
                )
        ));

        studyService.createOrReplaceSummary(new SummaryUpsertRequest(
                aiL1.id(),
                "Orquestração Map-Reduce Paralela para Documentos Extensos",
                """
                ## Visão Geral
                Ao sumarizar arquivos extensos (como apostilas de até **100 páginas**) com modelos de linguagem (**LLMs**), duas barreiras emergem: o limite de contexto e a latência de resposta. O padrão **Map-Reduce Paralelo** resolve ambos com previsibilidade.

                ## Conceitos-Chave
                - **Chunking Semântico:** Segmenta o texto respeitando quebras de parágrafos e seções para não cortar ideias ao meio.
                - **Fase Map (Concorrente):** Dispara múltiplos blocos em paralelo usando **Virtual Threads (JEP 444)** controladas por semáforo de concorrência.
                - **Fase Reduce (Consolidação):** Sintetiza os resumos parciais em uma saída estruturada única com tags e conceitos.
                - **Observabilidade de Tokens:** Monitorar `promptTokens`, `replyTokens` e latência permite governança real de FinOps.

                ## Checklist de Revisão
                - [ ] Quando usar Single-Shot versus Map-Reduce?
                - [ ] Como garantir resiliência contra erros 401, 429 e timeouts?
                """,
                List.of("ia-generativa", "map-reduce", "performance", "arquitetura"),
                "FILE_AI",
                "artigo-llm-long-context.pdf",
                4210,
                410,
                "gpt-4o-mini",
                true,
                List.of("LLMs", "Map-Reduce Paralelo", "Virtual Threads", "Arquitetura Limpa"),
                List.of(
                        new ConceptRelationInput("Virtual Threads", "Map-Reduce Paralelo", "paraleliza I/O em"),
                        new ConceptRelationInput("Map-Reduce Paralelo", "LLMs", "escala documentos longos para"),
                        new ConceptRelationInput("Arquitetura Limpa", "LLMs", "desacopla provedores de")
                )
        ));

        studyService.createOrReplaceSummary(new SummaryUpsertRequest(
                aiL2.id(),
                "Grafos de Conhecimento para Aprendizado Conectado",
                """
                ## Visão Geral
                **Grafos de Conhecimento** representam informações como nós (conceitos, aulas, entidades) ligados por arestas semânticas direcionadas. Aplicados à educação, revelam conexões interdisciplinares que pastas lineares escondem.

                ## Conceitos-Chave
                - **Extração Estruturada (System-1):** Prompts com esquema rígido extraem entidades e triplas `(origem, relação, destino)` diretamente em objetos tipados.
                - **Persistência Híbrida no PostgreSQL:** Tabelas de nós e arestas ao lado dos dados relacionais eliminam sincronização entre múltiplos bancos.
                - **Navegação Ativa:** A partir de um conceito conectado, o estudante identifica lacunas e dispara novos resumos sob demanda.
                """,
                List.of("grafos", "ia-generativa", "postgresql", "full-text-search"),
                "TOPIC_AI",
                null,
                510,
                315,
                "gpt-4o-mini",
                true,
                List.of("Grafo de Conhecimento", "LLMs", "PostgreSQL", "Extração Estruturada"),
                List.of(
                        new ConceptRelationInput("LLMs", "Extração Estruturada", "executa"),
                        new ConceptRelationInput("Extração Estruturada", "Grafo de Conhecimento", "alimenta"),
                        new ConceptRelationInput("PostgreSQL", "Grafo de Conhecimento", "armazena nos e arestas de")
                )
        ));

        log.info("Dados demonstrativos criados com sucesso.");
    }
}
