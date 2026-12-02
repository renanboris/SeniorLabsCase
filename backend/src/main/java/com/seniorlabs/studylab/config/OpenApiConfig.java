package com.seniorlabs.studylab.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI studyLabOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Resume AI — API Fullstack (Case SeniorLabs)")
                        .version("1.0.0")
                        .description("""
                                API REST do Espaco de Estudos Inteligente integrado ao Content Generator (Senior X / iAssist).
                                Inclui CRUD de disciplinas/aulas/resumos com tags, extracao de PDF/DOCX/TXT via Apache Tika,
                                busca Full-Text nativa em portugues no PostgreSQL, sumarizacao assincrona (Single-Shot e Map-Reduce paralelo)
                                e Grafo de Conhecimento de Estudos.
                                """)
                        .contact(new Contact().name("Resume AI — SeniorLabs Case")))
                .servers(List.of(new Server().url("/").description("Servidor Atual")));
    }
}
