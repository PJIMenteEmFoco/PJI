package br.edu.ifsp.mef.controller;

import java.util.Map;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import br.edu.ifsp.mef.service.UsuarioDetailsService;
import br.edu.ifsp.mef.service.RecuperacaoSenhaService;

@RestController
@RequestMapping("/minha-conta")
public class MinhaContaController {
    private final UsuarioDetailsService usuarios;
    private final RecuperacaoSenhaService recuperacao;
    private final PasswordEncoder encoder;
    public MinhaContaController(UsuarioDetailsService usuarios, RecuperacaoSenhaService recuperacao, PasswordEncoder encoder) {
        this.usuarios=usuarios; this.recuperacao=recuperacao; this.encoder=encoder;
    }
    @PostMapping("/senha")
    public ResponseEntity<Map<String,String>> senha(Authentication auth, @RequestBody Map<String,String> dados) {
        var usuario=usuarios.getByEmail(auth.getName());
        String atual=dados.getOrDefault("atual", ""), nova=dados.getOrDefault("nova", "");
        if(usuario==null || !encoder.matches(atual,usuario.getSenha())) return erro("Senha atual incorreta.");
        if(!nova.equals(dados.get("confirmacao"))) return erro("As senhas não coincidem.");
        if(!recuperacao.senhaAtendePolitica(nova) || nova.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72) return erro("Confira os critérios da nova senha.");
        if(!usuarios.atualizarSenha(usuario.getId(),nova)) return erro("Não foi possível salvar a senha.");
        return ResponseEntity.ok(Map.of("mensagem","Senha alterada com sucesso."));
    }
    @PostMapping("/desativar")
    public ResponseEntity<Map<String,String>> desativar(Authentication auth, @RequestBody Map<String,String> dados, jakarta.servlet.http.HttpServletRequest request, jakarta.servlet.http.HttpServletResponse response) {
        var usuario = usuarios.getByEmail(auth.getName());
        if (usuario == null || !encoder.matches(dados.getOrDefault("senha", ""), usuario.getSenha())) return erro("Senha incorreta.");
        if (!usuarios.desativarConta(usuario.getId())) return erro("Não foi possível desativar a conta.");
        new org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler().logout(request,response,auth);
        return ResponseEntity.ok(Map.of("mensagem","Conta desativada."));
    }
    private ResponseEntity<Map<String,String>> erro(String msg) {return ResponseEntity.badRequest().body(Map.of("mensagem",msg));}
}
