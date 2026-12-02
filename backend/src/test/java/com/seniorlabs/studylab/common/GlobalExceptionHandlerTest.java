package com.seniorlabs.studylab.common;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GlobalExceptionHandlerTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.standaloneSetup(new SampleController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void shouldReturn405InsteadOf500ForUnsupportedHttpMethod() throws Exception {
        mockMvc.perform(delete("/test/items"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("HTTP_405"));
    }

    @Test
    void shouldReturn415InsteadOf500ForUnsupportedMediaType() throws Exception {
        mockMvc.perform(post("/test/items")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("plain"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("HTTP_415"));
    }

    @Test
    void shouldReturn400InsteadOf500WhenMultipartFilePartIsMissing() throws Exception {
        mockMvc.perform(multipart("/test/upload"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("HTTP_400"));
    }

    @Test
    void shouldExposeFirstFieldErrorInValidationDetail() throws Exception {
        mockMvc.perform(post("/test/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.detail").value("O nome é obrigatório."))
                .andExpect(jsonPath("$.fields.name").value("O nome é obrigatório."));
    }

    @Test
    void shouldReturn400ForMalformedJsonAndInvalidUuid() throws Exception {
        mockMvc.perform(post("/test/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{malformed"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_JSON"));

        mockMvc.perform(get("/test/items/not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));
    }

    @RestController
    @RequestMapping("/test")
    static class SampleController {
        record SampleBody(
                @NotBlank(message = "O nome é obrigatório.")
                @Size(max = 50)
                String name
        ) {}

        @PostMapping(value = "/items", consumes = MediaType.APPLICATION_JSON_VALUE)
        String create(@Valid @RequestBody SampleBody body) {
            return body.name();
        }

        @GetMapping("/items/{id}")
        String get(@PathVariable UUID id) {
            return id.toString();
        }

        @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
        String upload(@RequestParam("file") MultipartFile file) {
            return file.getOriginalFilename();
        }
    }
}
