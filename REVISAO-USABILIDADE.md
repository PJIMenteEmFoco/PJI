# Revisão de usabilidade

Alterações: estado persistente do menu por perfil e sessão, confirmação de logout via POST, estado vazio dos chats, cards reais de turmas no dashboard do professor, calendário compacto do aluno com cabeçalho do professor, borda do dia atual, diálogo de convite nos detalhes da turma, alteração autenticada de senha com BCrypt e validação da senha atual.

## Executar no PowerShell

Use o mesmo banco existente. Configure MEF_DB_URL e MEF_DB_PASSWORD como antes.
Para enviar e-mails, configure MEF_SMTP_USER e MEF_SMTP_PASSWORD com uma conta SMTP autorizada (para Gmail, senha de app quando disponível). Não use a senha normal da conta nem inclua segredos no código. O endereço MEF_CONVITES_URL_BASE deve ser acessível ao destinatário; localhost só funciona na própria máquina. Execute .\mvnw.cmd spring-boot:run.

## Limitações

Não houve teste integrado com PostgreSQL, SMTP, navegador ou compilação Maven neste ambiente. Permanecem pendentes a confirmação de envio de convites, exclusão de conta, relatórios, salvamento de eventos e atividades, autorização e vínculos do chat e demais testes funcionais. Não há alteração de esquema SQL nesta revisão. Não substituir a versão anterior sem testar.
