package com.ada.movieflix;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/filmes")
public class FilmeController {

    private final FilmeRepository filmeRepo;
    private final AvaliacaoRepository avaliacaoRepo;

    public FilmeController(FilmeRepository filmeRepo, AvaliacaoRepository avaliacaoRepo) {
        this.filmeRepo = filmeRepo;
        this.avaliacaoRepo = avaliacaoRepo;
    }

    @GetMapping
    public List<Filme> listar() {
        return filmeRepo.findAll();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Filme criar(@RequestBody Filme filme) {
        return filmeRepo.save(filme);
    }

    @PostMapping("/{id}/avaliacoes")
    @ResponseStatus(HttpStatus.CREATED)
    public Avaliacao avaliar(@PathVariable Long id, @RequestBody Avaliacao avaliacao) {
        if (avaliacao.getNota() == null || avaliacao.getNota() < 1 || avaliacao.getNota() > 5) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A nota deve ser entre 1 e 5.");
        }

        Filme filme = filmeRepo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Filme não encontrado."));

        avaliacao.setFilme(filme);
        return avaliacaoRepo.save(avaliacao);
    }

    @GetMapping("/{id}/avaliacoes")
    public List<Avaliacao> listarAvaliacoes(@PathVariable Long id) {
        if (!filmeRepo.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Filme não encontrado.");
        }
        return avaliacaoRepo.findByFilmeId(id);
    }
}