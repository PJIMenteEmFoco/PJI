package br.edu.ifsp.mef.controller;

import java.util.List;
import java.util.Map;

import br.edu.ifsp.mef.model.CriarAtividadeRequest.PerguntaAbertaInput;
import br.edu.ifsp.mef.service.CriarAtividadeService;
import br.edu.ifsp.mef.service.LeituraIaService;
import br.edu.ifsp.mef.service.LeituraPdfService;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/{perfil:professor|psicopedagogo}/tarefas/{id}")
public class LeituraGuiadaController {
    public record GerarPerguntas(int trecho, String texto, int quantidade) {}

    private final CriarAtividadeService criacao;
    private final LeituraPdfService pdf;
    private final LeituraIaService ia;

    public LeituraGuiadaController(CriarAtividadeService criacao, LeituraPdfService pdf, LeituraIaService ia) {
        this.criacao = criacao;
        this.pdf = pdf;
        this.ia = ia;
    }

    @GetMapping(value = "/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<FileSystemResource> visualizar(@PathVariable Long id, Authentication auth) {
        var arquivo = criacao.localizarPdf(id, email(auth));
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename("leitura.pdf").build().toString())
                .body(new FileSystemResource(arquivo));
    }

    @PostMapping("/leitura/extrair")
    public LeituraPdfService.Extracao extrair(@PathVariable Long id, Authentication auth) {
        return pdf.extrair(criacao.localizarPdf(id, email(auth)));
    }

    @PostMapping(value = "/leitura/perguntas", consumes = MediaType.APPLICATION_JSON_VALUE)
    public List<PerguntaAbertaInput> perguntas(@PathVariable Long id, @RequestBody GerarPerguntas dados,
            Authentication auth) {
        criacao.autorizarLeituraRascunho(id, email(auth));
        if (dados == null) {
            throw new IllegalArgumentException("Envie o trecho revisado.");
        }
        return ia.gerar(dados.trecho(), dados.texto(), dados.quantidade());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> entradaInvalida(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(Map.of("mensagem", ex.getMessage()));
    }

    private static String email(Authentication auth) {
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(String.valueOf(auth.getPrincipal()))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Faça login para continuar.");
        }
        return auth.getName();
    }
}
