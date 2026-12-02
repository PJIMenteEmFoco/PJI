# Revisão 3 — Mente em Foco
Base: revisão 2. Alterações adicionais: desativação autenticada com senha e logout; bloqueio de login de conta desativada; relatórios manuais sem título digitado, busca por nome e campo de intervenções; contatos profissionais vinculados no chat, autorização de histórico e remetente e restrição de assinatura WebSocket; remetente SMTP explícito e código no convite; reordenação de alternativas mantendo a resposta correta.

## Executar no PowerShell
Use o mesmo banco PJI. Configure MEF_DB_URL e MEF_DB_PASSWORD como antes. Para Gmail, configure MEF_SMTP_USER com a conta remetente e MEF_SMTP_PASSWORD com uma senha de app válida, não a senha normal. Não compartilhe credenciais. MEF_CONVITES_URL_BASE deve ser a URL acessível ao destinatário; localhost só funciona na própria máquina do servidor. Execute .\mvnw.cmd spring-boot:run.

## Limites e validação
Node --check nos JS alterados. Maven wrapper não conseguiu baixar Maven neste ambiente; compilação Java e testes de integração não executados. Não há credenciais SMTP nem PostgreSQL de teste. Desativação não é exclusão definitiva; preserva registros. Não foi implementada entrada por código digitado separado do link. Ainda é necessário validar criação de tarefas/eventos, filtros, calendário, navegação, chat e convites no navegador. Não considerar todos os 17 testes aprovados. Não houve alteração manual do esquema do banco.
