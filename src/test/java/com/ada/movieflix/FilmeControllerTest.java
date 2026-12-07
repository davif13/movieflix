package com.ada.movieflix;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class FilmeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void deveCadastrarFilmeEAvaliarComNota() throws Exception {
        mockMvc.perform(post("/filmes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"O Auto da Compadecida\",\"genero\":\"Comedia\",\"ano\":2000}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1));

        mockMvc.perform(post("/filmes/1/avaliacoes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nota\":5,\"comentario\":\"Classico\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nota").value(5));

        mockMvc.perform(get("/filmes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].titulo").value("O Auto da Compadecida"))
                .andExpect(jsonPath("$[0].mediaNotas").value(5.0));
    }
}